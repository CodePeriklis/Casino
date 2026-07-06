package com.example.myfrouta.manager.ui;

import android.app.AlertDialog;
import android.content.res.AssetManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.example.myfrouta.manager.R;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import frout.Game;

/** Shows every game bundled from the backend /games folder and lets managers add/remove/edit it. */
public class AddGameActivity extends BaseManagerActivity {

    private final List<GameCatalogEntry> catalog = new ArrayList<>();
    private final Set<String> activeGameNames = new HashSet<>();
    private final Map<String, Game> activeGamesByName = new HashMap<>();
    // Game name -> ACTIVE / INACTIVE / NOT_ADDED, from the manager-only status request.
    private final Map<String, String> statusByName = new HashMap<>();

    private GridLayout gridGameCatalog;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_game);

        gridGameCatalog = findViewById(R.id.gridGameCatalog);
        tvResult = findViewById(R.id.tvAddResult);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        catalog.addAll(loadGameCatalog());
        renderCatalog();

        if (catalog.isEmpty()) {
            showResult("No game files were found in /games.");
        } else {
            showResult("Loaded " + catalog.size() + " game files.");
            refreshActiveGames();
            refreshStatuses();
        }
    }

    /** Asks the backend for the ACTIVE / INACTIVE / NOT_ADDED status of every catalog game. */
    private void refreshStatuses() {
        List<String> names = new ArrayList<>();
        for (GameCatalogEntry entry : catalog) {
            names.add(entry.game.getGameName());
        }
        if (names.isEmpty()) {
            return;
        }

        runAsync(() -> managerService.getGameStatuses(names), (result, error) -> {
            if (error != null || result == null) {
                return;
            }
            statusByName.clear();
            statusByName.putAll(result);
            renderCatalog();
        });
    }

    /** Display text for the status label above a tile. */
    private String statusFor(GameCatalogEntry entry) {
        String status = statusByName.get(entry.game.getGameName());
        if ("ACTIVE".equals(status)) {
            return "ACTIVE";
        }
        if ("INACTIVE".equals(status)) {
            return "INACTIVE";
        }
        return "NOT ADDED";
    }

    private void refreshActiveGames() {
        runAsync(() -> managerService.listActiveGames(), (games, error) -> {
            if (error != null || games == null) {
                return;
            }

            activeGameNames.clear();
            activeGamesByName.clear();
            for (Game game : games) {
                if (game != null && game.getGameName() != null) {
                    String key = normalize(game.getGameName());
                    activeGameNames.add(key);
                    activeGamesByName.put(key, game);
                }
            }
            renderCatalog();
        });
    }

    private void renderCatalog() {
        gridGameCatalog.removeAllViews();
        for (GameCatalogEntry entry : catalog) {
            gridGameCatalog.addView(createGameTile(entry));
        }
    }

    private LinearLayout createGameTile(GameCatalogEntry entry) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(8), dp(8), dp(8), dp(10));
        tile.setBackgroundResource(R.drawable.bg_game_tile);

        GridLayout.LayoutParams tileParams = new GridLayout.LayoutParams();
        tileParams.width = 0;
        tileParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        tileParams.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        tileParams.setMargins(dp(6), dp(6), dp(6), dp(12));
        tile.setLayoutParams(tileParams);

        tile.addView(createStatusLabel(statusFor(entry)));

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackgroundResource(R.drawable.bg_game_icon_box);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(132));
        iconBox.setLayoutParams(iconParams);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (entry.imageBytes != null) {
            Bitmap bitmap = BitmapFactory.decodeByteArray(entry.imageBytes, 0, entry.imageBytes.length);
            icon.setImageBitmap(bitmap);
        } else {
            icon.setImageResource(android.R.drawable.ic_menu_gallery);
            icon.setColorFilter(Color.WHITE);
        }
        iconBox.addView(icon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView label = new TextView(this);
        label.setText(entry.game.getGameName());
        label.setTextColor(Color.WHITE);
        label.setTextSize(15);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(false);
        label.setBackgroundColor(Color.argb(178, 17, 24, 39));
        label.setPadding(dp(4), dp(5), dp(4), dp(5));
        FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        iconBox.addView(label, labelParams);
        tile.addView(iconBox);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.setMargins(0, dp(8), 0, 0);
        actions.setLayoutParams(actionsParams);

        // Left slot: ONLY close if the game is active; otherwise ONLY check.
        // Check adds a not-added game, or re-enables a disabled (inactive) one.
        String status = statusFor(entry);
        if ("ACTIVE".equals(status)) {
            ImageButton remove = createSymbolButton(R.drawable.close);
            remove.setContentDescription("Remove " + entry.game.getGameName());
            remove.setOnClickListener(v -> removeGame(entry));
            actions.addView(remove);
        } else if ("INACTIVE".equals(status)) {
            ImageButton enable = createSymbolButton(R.drawable.check);
            enable.setContentDescription("Enable " + entry.game.getGameName());
            enable.setOnClickListener(v -> enableGame(entry));
            actions.addView(enable);
        } else {
            ImageButton add = createSymbolButton(R.drawable.check);
            add.setContentDescription("Add " + entry.game.getGameName());
            add.setOnClickListener(v -> addGame(entry));
            actions.addView(add);
        }

        // Right slot: edit pencil, always shown.
        ImageButton edit = createSymbolButton(R.drawable.pencil);
        edit.setContentDescription("Edit " + entry.game.getGameName());
        edit.setOnClickListener(v -> showEditPanel(entry));
        actions.addView(edit);

        tile.addView(actions);
        tile.setAlpha(activeGameNames.contains(normalize(entry.game.getGameName())) ? 1.0f : 0.88f);
        return tile;
    }

    private TextView createStatusLabel(String status) {
        TextView label = new TextView(this);
        label.setText(status);
        label.setAllCaps(true);
        label.setTextSize(11);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(Color.WHITE);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(6), dp(3), dp(6), dp(3));

        int color;
        if ("ACTIVE".equals(status)) {
            color = Color.rgb(22, 163, 74);      // green
        } else if ("INACTIVE".equals(status)) {
            color = Color.rgb(220, 38, 38);      // red
        } else {
            color = Color.rgb(107, 114, 128);    // gray = not added
        }
        label.setBackgroundColor(color);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(6));
        label.setLayoutParams(params);
        return label;
    }

    private ImageButton createSymbolButton(int imageRes) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(imageRes);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setAdjustViewBounds(true);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(4), dp(4), dp(4), dp(4));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(46), 1f);
        params.setMargins(dp(5), 0, dp(5), 0);
        button.setLayoutParams(params);
        return button;
    }

    private void showEditPanel(GameCatalogEntry entry) {
        String gameName = entry.game.getGameName();
        Game currentGame = currentGameFor(entry);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(18), dp(20), dp(18));
        panel.setBackgroundResource(R.drawable.bg_edit_dialog_glass);

        TextView title = new TextView(this);
        title.setText("Edit " + gameName);
        title.setTextColor(Color.rgb(17, 24, 39));
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        panel.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView riskLabel = fieldLabel("Risk");
        panel.addView(riskLabel);

        RadioGroup riskGroup = new RadioGroup(this);
        riskGroup.setOrientation(RadioGroup.HORIZONTAL);
        riskGroup.setGravity(Gravity.CENTER);
        String currentRisk = normalizeRisk(currentGame.getRiskLevel());
        addRiskOption(riskGroup, "low", currentRisk);
        addRiskOption(riskGroup, "medium", currentRisk);
        addRiskOption(riskGroup, "high", currentRisk);
        panel.addView(riskGroup);

        TextView minLabel = fieldLabel("Min bet");
        panel.addView(minLabel);
        EditText minBet = betField(currentGame.getMinbet());
        panel.addView(minBet);

        TextView maxLabel = fieldLabel("Max bet");
        panel.addView(maxLabel);
        EditText maxBet = betField(currentGame.getMaxbet());
        panel.addView(maxBet);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsParams.setMargins(0, dp(18), 0, 0);
        actions.setLayoutParams(actionsParams);

        Button cancel = dialogButton("Cancel", false);
        Button save = dialogButton("Save", true);
        actions.addView(cancel);
        actions.addView(save);
        panel.addView(actions);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(panel)
                .create();

        cancel.setOnClickListener(v -> dialog.dismiss());
        save.setOnClickListener(v -> {
            String key = normalize(gameName);
            Double newMin = parseBet(minBet);
            Double newMax = parseBet(maxBet);
            String newRisk = selectedRisk(riskGroup);

            if (newMin == null || newMax == null) {
                showResult("Min and max bet must be valid numbers.");
                return;
            }
            if (newMin < 0.1) {
                showResult("MinBet must be >= 0.1.");
                return;
            }
            if (newMax < newMin) {
                showResult("MaxBet must be >= MinBet.");
                return;
            }

            if (!activeGameNames.contains(key)) {
                entry.game = copyGameWithSettings(entry.game, newRisk, newMin, newMax);
                showResult(gameName + " catalog settings saved. Press the check mark to add it.");
                dialog.dismiss();
                renderCatalog();
                return;
            }

            Game latestGame = currentGameFor(entry);
            showResult("Saving " + gameName + "...");
            runAsync(
                    () -> saveGameSettings(gameName, latestGame, newRisk, newMin, newMax),
                    (result, error) -> {
                        if (error != null) {
                            showResult("Error: " + error.getMessage());
                            return;
                        }
                        showResult(result);
                        if (!isFailure(result)) {
                            dialog.dismiss();
                            refreshActiveGames();
                        }
                    });
        });

        dialog.setOnShowListener(d -> applyGlassDialogWindow(dialog));
        dialog.show();
    }

    private Button dialogButton(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(primary ? Color.WHITE : Color.rgb(17, 24, 39));
        button.setBackgroundResource(primary
                ? R.drawable.bg_manager_primary_button
                : R.drawable.bg_glass_secondary_button);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1f);
        params.setMargins(dp(5), 0, dp(5), 0);
        button.setLayoutParams(params);
        return button;
    }

    private void applyGlassDialogWindow(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams attrs = window.getAttributes();
        attrs.dimAmount = 0.48f;
        attrs.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.9f);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            attrs.setBlurBehindRadius(dp(48));
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
        }
        window.setAttributes(attrs);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    }

    private TextView fieldLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Color.rgb(17, 24, 39));
        label.setTextSize(14);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(12), 0, dp(4));
        label.setLayoutParams(params);
        return label;
    }

    private EditText betField(double value) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setText(formatBet(value));
        field.setSelectAllOnFocus(true);
        field.setTextColor(Color.rgb(17, 24, 39));
        field.setTextSize(16);
        field.setMinHeight(dp(48));
        field.setBackgroundResource(R.drawable.bg_manager_input);
        field.setPadding(dp(12), 0, dp(12), 0);
        return field;
    }

    private void addRiskOption(RadioGroup group, String risk, String currentRisk) {
        RadioButton option = new RadioButton(this);
        option.setId(View.generateViewId());
        option.setText(capitalize(risk));
        option.setTag(risk);
        option.setTextSize(15);
        option.setTextColor(Color.rgb(17, 24, 39));
        option.setPadding(dp(4), 0, dp(8), 0);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
            int[] colors = new int[]{Color.rgb(246, 200, 95), Color.rgb(75, 85, 99)};
            option.setButtonTintList(new ColorStateList(states, colors));
        }
        group.addView(option);
        if (risk.equals(currentRisk)) {
            group.check(option.getId());
        }
    }

    private String selectedRisk(RadioGroup riskGroup) {
        int selectedId = riskGroup.getCheckedRadioButtonId();
        if (selectedId == -1) {
            return "medium";
        }
        View selected = riskGroup.findViewById(selectedId);
        Object tag = selected == null ? null : selected.getTag();
        return tag == null ? "medium" : tag.toString();
    }

    private Game currentGameFor(GameCatalogEntry entry) {
        Game active = activeGamesByName.get(normalize(entry.game.getGameName()));
        return active == null ? entry.game : active;
    }

    private Game copyGameWithSettings(Game source, String risk, double minBet, double maxBet) {
        return new Game(
                source.getGameName(),
                source.getProviderName(),
                source.getStars(),
                source.getNoOfVotes(),
                source.getGameLogo(),
                minBet,
                maxBet,
                risk,
                source.getHashKey());
    }

    private String saveGameSettings(String gameName,
                                    Game currentGame,
                                    String newRisk,
                                    double newMinBet,
                                    double newMaxBet) {
        boolean riskChanged = !newRisk.equalsIgnoreCase(currentGame.getRiskLevel());
        boolean minChanged = changed(newMinBet, currentGame.getMinbet());
        boolean maxChanged = changed(newMaxBet, currentGame.getMaxbet());

        if (!riskChanged && !minChanged && !maxChanged) {
            return "No changes for " + gameName + ".";
        }

        List<String> responses = new ArrayList<>();
        if (riskChanged) {
            responses.add(managerService.updateRisk(gameName, newRisk));
        }

        if (minChanged && maxChanged) {
            if (newMinBet > currentGame.getMaxbet()) {
                responses.add(managerService.changeMaxBet(gameName, newMaxBet));
                responses.add(managerService.changeMinBet(gameName, newMinBet));
            } else {
                responses.add(managerService.changeMinBet(gameName, newMinBet));
                responses.add(managerService.changeMaxBet(gameName, newMaxBet));
            }
        } else if (minChanged) {
            responses.add(managerService.changeMinBet(gameName, newMinBet));
        } else if (maxChanged) {
            responses.add(managerService.changeMaxBet(gameName, newMaxBet));
        }

        for (String response : responses) {
            if (isFailure(response)) {
                return response;
            }
        }
        return gameName + " settings updated.";
    }

    private void addGame(GameCatalogEntry entry) {
        String gameName = entry.game.getGameName();
        if (activeGameNames.contains(normalize(gameName))) {
            showResult(gameName + " already exists.");
            return;
        }

        showResult("Adding " + gameName + "...");
        runAsync(() -> managerService.addGame(entry.game), (result, error) -> {
            if (error != null) {
                showResult("Error: " + error.getMessage());
                return;
            }

            String message = formatAddMessage(gameName, result);
            if (isSuccessfulAdd(message)) {
                activeGameNames.add(normalize(gameName));
                refreshActiveGames();
                refreshStatuses();
            }
            showResult(message);
        });
    }

    private void enableGame(GameCatalogEntry entry) {
        String gameName = entry.game.getGameName();
        showResult("Enabling " + gameName + "...");
        runAsync(() -> managerService.enableGame(gameName), (result, error) -> {
            if (error != null) {
                showResult("Error: " + error.getMessage());
                return;
            }
            // Refresh so the tile flips back to ACTIVE (shows the close button).
            refreshActiveGames();
            refreshStatuses();
            showResult(result);
        });
    }

    private void removeGame(GameCatalogEntry entry) {
        showResult("Removing " + entry.game.getGameName() + "...");
        runAsync(() -> managerService.removeGame(entry.game.getGameName()), (result, error) -> {
            if (error != null) {
                showResult("Error: " + error.getMessage());
                return;
            }

            String message = formatRemoveMessage(entry.game.getGameName(), result);
            if (isSuccessfulRemove(result)) {
                activeGameNames.remove(normalize(entry.game.getGameName()));
                activeGamesByName.remove(normalize(entry.game.getGameName()));
                renderCatalog();
                refreshStatuses();
            }
            showResult(message);
        });
    }

    private List<GameCatalogEntry> loadGameCatalog() {
        List<GameCatalogEntry> entries = new ArrayList<>();
        Set<String> seenNames = new HashSet<>();
        AssetManager assets = getAssets();

        loadEntriesFromBase(assets, "games", entries, seenNames);
        loadEntriesFromBase(assets, "", entries, seenNames);

        Collections.sort(entries, Comparator.comparing(
                entry -> entry.game.getGameName().toLowerCase(Locale.US)));
        return entries;
    }

    private void loadEntriesFromBase(AssetManager assets,
                                     String basePath,
                                     List<GameCatalogEntry> entries,
                                     Set<String> seenNames) {
        try {
            String[] folders = assets.list(basePath);
            if (folders == null) {
                return;
            }

            for (String folder : folders) {
                String folderPath = joinAssetPath(basePath, folder);
                String[] folderFiles = assets.list(folderPath);
                if (folderFiles == null || folderFiles.length == 0) {
                    continue;
                }

                String jsonFile = findJsonFile(folderFiles);
                if (jsonFile == null) {
                    continue;
                }

                GameCatalogEntry entry = readEntry(assets, folderPath, jsonFile);
                if (entry != null && seenNames.add(normalize(entry.game.getGameName()))) {
                    entries.add(entry);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private GameCatalogEntry readEntry(AssetManager assets, String folderPath, String jsonFile) {
        try {
            String jsonPath = joinAssetPath(folderPath, jsonFile);
            JSONObject obj = new JSONObject(readAssetText(assets, jsonPath));

            String gameName = obj.getString("GameName");
            String provider = obj.getString("ProviderName");
            double stars = obj.getDouble("Stars");
            int votes = obj.getInt("NoOfVotes");
            String logo = obj.optString("GameLogo", "");
            double minBet = obj.getDouble("MinBet");
            double maxBet = obj.getDouble("MaxBet");
            String risk = obj.getString("RiskLevel");
            String hash = obj.getString("HashKey");

            String logoAssetPath = logo.isEmpty() ? null : joinAssetPath(folderPath, logo);
            byte[] imageBytes = logoAssetPath == null ? null : readAssetBytesQuietly(assets, logoAssetPath);
            String logoPayload = imageBytes == null
                    ? logo
                    : Base64.encodeToString(imageBytes, Base64.NO_WRAP);

            Game game = new Game(gameName, provider, stars, votes, logoPayload, minBet, maxBet, risk, hash);
            return new GameCatalogEntry(game, imageBytes);
        } catch (Exception e) {
            return null;
        }
    }

    private String findJsonFile(String[] files) {
        for (String file : files) {
            if (file.toLowerCase(Locale.US).endsWith(".json")) {
                return file;
            }
        }
        return null;
    }

    private String readAssetText(AssetManager assets, String assetPath) throws Exception {
        return new String(readAssetBytes(assets, assetPath), StandardCharsets.UTF_8);
    }

    private byte[] readAssetBytesQuietly(AssetManager assets, String assetPath) {
        try {
            return readAssetBytes(assets, assetPath);
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] readAssetBytes(AssetManager assets, String assetPath) throws Exception {
        try (InputStream in = assets.open(assetPath);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private String joinAssetPath(String base, String child) {
        if (base == null || base.isEmpty()) {
            return child;
        }
        return base + "/" + child;
    }

    private boolean isSuccessfulAdd(String message) {
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase(Locale.US);
        return !lower.startsWith("failed")
                && (lower.contains("added") || lower.contains("updated") || lower.contains("already"));
    }

    private boolean isSuccessfulRemove(String message) {
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase(Locale.US);
        return lower.contains("removed successfully") || lower.contains("removed_on_replica");
    }

    private boolean isFailure(String message) {
        if (message == null) {
            return true;
        }
        String lower = message.toLowerCase(Locale.US);
        return lower.contains("no response")
                || lower.startsWith("failed")
                || lower.contains("not_found")
                || lower.contains("must be")
                || lower.contains("cannot");
    }

    private String formatAddMessage(String gameName, String response) {
        if (response == null) {
            return "No response from Master. Check that the Master is running.";
        }
        if ("GAME_ALREADY_EXISTS".equals(response)) {
            return gameName + " already exists.";
        }
        return response;
    }

    private String formatRemoveMessage(String gameName, String response) {
        if (response == null) {
            return "No response from Master. Check that the Master is running.";
        }
        if ("GAME_NOT_FOUND".equals(response)) {
            return gameName + " was never in the app in the first place.";
        }
        if ("GAME WAS DISABLED PREVIOUSLY".equals(response)) {
            return gameName + " is already removed from the app.";
        }
        return response;
    }

    private Double parseBet(EditText field) {
        try {
            return Double.parseDouble(field.getText().toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    private boolean changed(double left, double right) {
        return Math.abs(left - right) > 0.0001;
    }

    private String formatBet(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.2f", value);
    }

    private String normalizeRisk(String value) {
        String risk = value == null ? "" : value.trim().toLowerCase(Locale.US);
        if (risk.equals("low") || risk.equals("medium") || risk.equals("high")) {
            return risk;
        }
        return "medium";
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.substring(0, 1).toUpperCase(Locale.US) + value.substring(1);
    }

    private void showResult(String message) {
        tvResult.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.US);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static class GameCatalogEntry {
        Game game;
        final byte[] imageBytes;

        GameCatalogEntry(Game game, byte[] imageBytes) {
            this.game = game;
            this.imageBytes = imageBytes;
        }
    }
}