package com.example.myfrouta.manager.ui;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import frout.Game;

/** Shows every game bundled from the backend /games folder and lets managers add/remove it. */
public class AddGameActivity extends BaseManagerActivity {

    private final List<GameCatalogEntry> catalog = new ArrayList<>();
    private final Set<String> activeGameNames = new HashSet<>();

    private GridLayout gridGameCatalog;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_game);

        gridGameCatalog = findViewById(R.id.gridGameCatalog);
        tvResult = findViewById(R.id.tvAddResult);

        catalog.addAll(loadGameCatalog());
        renderCatalog();

        if (catalog.isEmpty()) {
            showResult("No game files were found in /games.");
        } else {
            showResult("Loaded " + catalog.size() + " game files.");
            refreshActiveGames();
        }
    }

    private void refreshActiveGames() {
        runAsync(() -> managerService.listActiveGames(), (games, error) -> {
            if (error != null || games == null) {
                return;
            }

            activeGameNames.clear();
            for (Game game : games) {
                if (game != null && game.getGameName() != null) {
                    activeGameNames.add(normalize(game.getGameName()));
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

        Button remove = createSymbolButton("X", R.drawable.bg_remove_symbol);
        remove.setContentDescription("Remove " + entry.game.getGameName());
        remove.setOnClickListener(v -> removeGame(entry));
        actions.addView(remove);

        Button add = createSymbolButton("\u2713", R.drawable.bg_add_symbol);
        add.setContentDescription("Add " + entry.game.getGameName());
        add.setOnClickListener(v -> addGame(entry));
        actions.addView(add);

        tile.addView(actions);
        tile.setAlpha(activeGameNames.contains(normalize(entry.game.getGameName())) ? 1.0f : 0.88f);
        return tile;
    }

    private Button createSymbolButton(String text, int backgroundRes) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(20);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setPadding(0, 0, 0, 0);
        button.setBackgroundResource(backgroundRes);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(46), 1f);
        params.setMargins(dp(5), 0, dp(5), 0);
        button.setLayoutParams(params);
        return button;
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
                renderCatalog();
            }
            showResult(message);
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
                renderCatalog();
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
        final Game game;
        final byte[] imageBytes;

        GameCatalogEntry(Game game, byte[] imageBytes) {
            this.game = game;
            this.imageBytes = imageBytes;
        }
    }
}
