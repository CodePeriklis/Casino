package com.example.myfrouta;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.PlayerService;
import com.example.myfrouta.util.Constants;
import com.example.myfrouta.util.ReviewDialogHelper;

import java.util.Locale;

import frout.Requests.MinesPlayResponse;

// Mines one-shot screen: asks backend to open N boxes, then reveals the returned indexes.
public class MinesGameActivity extends AppCompatActivity {

    private PlayerService playerService;

    private String backendGameName;
    private String displayGameName;
    private String providerName;
    private String riskLevel;
    private String betCategory;

    private double minBet;
    private double maxBet;
    private double currentBalance;
    private double avgRating;
    private int boxesToOpen = 3;
    private boolean loading = false;

    private TextView tvMinesTitle;
    private TextView tvMinesSubtitle;
    private TextView tvMinesAvgRating;
    private TextView tvMinesBalance;
    private TextView tvMinesBoxesValue;
    private TextView tvMinesResultTitle;
    private TextView tvMinesResultDetails;
    private EditText etMinesBet;
    private Button btnMinesBet;
    private ImageButton btnMinesReview;
    private ImageButton btnMinesBack;
    private View resultPanel;

    private final FrameLayout[] tileContainers = new FrameLayout[10];
    private final ImageView[] tileIcons = new ImageView[10];
    private final TextView[] tileTexts = new TextView[10];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mines_game);

        bindViews();
        readIntentExtras();
        setupPlayerService();
        setupUi();
        setupClicks();
        resetBoard();
        refreshBalanceFromBackend();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void bindViews() {
        // Bind the static controls and the ten board tiles from XML.
        tvMinesTitle = findViewById(R.id.tvMinesTitle);
        tvMinesSubtitle = findViewById(R.id.tvMinesSubtitle);
        tvMinesAvgRating = findViewById(R.id.tvMinesAvgRating);
        tvMinesBalance = findViewById(R.id.tvMinesBalance);
        tvMinesBoxesValue = findViewById(R.id.tvMinesBoxesValue);
        tvMinesResultTitle = findViewById(R.id.tvMinesResultTitle);
        tvMinesResultDetails = findViewById(R.id.tvMinesResultDetails);
        etMinesBet = findViewById(R.id.etMinesBet);
        btnMinesBet = findViewById(R.id.btnMinesBet);
        btnMinesReview = findViewById(R.id.btnMinesReview);
        btnMinesBack = findViewById(R.id.btnMinesBack);
        resultPanel = findViewById(R.id.minesResultPanel);

        int[] tileIds = {
                R.id.tileMines0, R.id.tileMines1, R.id.tileMines2, R.id.tileMines3, R.id.tileMines4,
                R.id.tileMines5, R.id.tileMines6, R.id.tileMines7, R.id.tileMines8, R.id.tileMines9
        };
        int[] iconIds = {
                R.id.ivMinesTile0Icon, R.id.ivMinesTile1Icon, R.id.ivMinesTile2Icon, R.id.ivMinesTile3Icon, R.id.ivMinesTile4Icon,
                R.id.ivMinesTile5Icon, R.id.ivMinesTile6Icon, R.id.ivMinesTile7Icon, R.id.ivMinesTile8Icon, R.id.ivMinesTile9Icon
        };
        int[] textIds = {
                R.id.tvMinesTile0Text, R.id.tvMinesTile1Text, R.id.tvMinesTile2Text, R.id.tvMinesTile3Text, R.id.tvMinesTile4Text,
                R.id.tvMinesTile5Text, R.id.tvMinesTile6Text, R.id.tvMinesTile7Text, R.id.tvMinesTile8Text, R.id.tvMinesTile9Text
        };

        for (int i = 0; i < 10; i++) {
            tileContainers[i] = findViewById(tileIds[i]);
            tileIcons[i] = findViewById(iconIds[i]);
            tileTexts[i] = findViewById(textIds[i]);
        }
    }

    private void readIntentExtras() {
        // PlayerActivity sends game metadata here so this screen does not need to search again.
        Intent intent = getIntent();

        String gameName = intent.getStringExtra("gameName");
        backendGameName = intent.getStringExtra("backendGameName");
        if (isBlank(backendGameName)) {
            backendGameName = gameName;
        }

        displayGameName = intent.getStringExtra("displayGameName");
        if (isBlank(displayGameName)) {
            displayGameName = isBlank(backendGameName) ? "Mines" : backendGameName;
        }

        providerName = intent.getStringExtra("providerName");
        riskLevel = intent.getStringExtra("riskLevel");
        betCategory = intent.getStringExtra("betCategory");
        minBet = intent.getDoubleExtra("minBet", 1.0);
        maxBet = intent.getDoubleExtra("maxBet", 100.0);
        currentBalance = intent.getDoubleExtra("currentBalance", 0.0);
        avgRating = intent.getDoubleExtra("stars", 0.0);
    }

    private void setupPlayerService() {
        // Mines still talks to the Java Master through the shared TCP service layer.
        String currentPlayerId = getIntent().getStringExtra("PLAYER_ID");
        if (isBlank(currentPlayerId)) {
            currentPlayerId = getIntent().getStringExtra("playerId");
        }
        if (isBlank(currentPlayerId)) {
            currentPlayerId = Constants.DEFAULT_PLAYER_ID;
        }

        playerService = new PlayerService(
                currentPlayerId,
                Constants.MASTER_HOST,
                Constants.MASTER_PORT
        );
    }

    private void setupUi() {
        // Fill labels and limits before the first backend response arrives.
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(displayGameName);
        }

        tvMinesTitle.setText(displayGameName);
        tvMinesSubtitle.setText(buildSubtitle());
        updateAvgRatingUI();
        etMinesBet.setText(formatMoney(Math.max(1.0, minBet)));
        updateBoxesUI();
        updateBalanceUI();
    }

    private void updateAvgRatingUI() {
        tvMinesAvgRating.setText(String.format(Locale.US, "Average rating: %.1f/5", avgRating));
    }

    private void setupClicks() {
        // Stepper buttons change only the requested boxes count; backend decides the result.
        btnMinesBack.setOnClickListener(v -> finish());

        btnMinesReview.setOnClickListener(v -> {
            animatePress(v);
            ReviewDialogHelper.show(this, playerService, backendGameName, displayGameName,
                    newAverage -> {
                        avgRating = newAverage;
                        updateAvgRatingUI();
                    });
        });

        findViewById(R.id.btnMinesBoxesMinus).setOnClickListener(v -> {
            animatePress(v);
            if (boxesToOpen > 1) {
                boxesToOpen--;
                updateBoxesUI();
            }
        });

        findViewById(R.id.btnMinesBoxesPlus).setOnClickListener(v -> {
            animatePress(v);
            if (boxesToOpen < 10) {
                boxesToOpen++;
                updateBoxesUI();
            }
        });

        findViewById(R.id.btnMinesBetMinus).setOnClickListener(v -> {
            animatePress(v);
            double amount = parseBetOrDefault(Math.max(1.0, minBet));
            amount = Math.max(minBet, amount - 1.0);
            etMinesBet.setText(formatMoney(amount));
            etMinesBet.setSelection(etMinesBet.getText().length());
        });

        findViewById(R.id.btnMinesBetPlus).setOnClickListener(v -> {
            animatePress(v);
            double amount = parseBetOrDefault(Math.max(1.0, minBet));
            amount = Math.min(maxBet, amount + 1.0);
            etMinesBet.setText(formatMoney(amount));
            etMinesBet.setSelection(etMinesBet.getText().length());
        });

        btnMinesBet.setOnClickListener(v -> playMinesRound());
    }

    private void playMinesRound() {
        // Validate UI input before creating the one-shot Mines request.
        if (loading) {
            return;
        }

        double amount;
        try {
            amount = Double.parseDouble(etMinesBet.getText().toString().trim());
        } catch (Exception e) {
            showToast("Invalid bet");
            return;
        }

        if (amount < minBet || amount > maxBet) {
            showToast("Invalid bet");
            return;
        }

        if (boxesToOpen < 1 || boxesToOpen > 10) {
            showToast("Invalid boxesToOpen");
            return;
        }

        if (isBlank(backendGameName)) {
            showToast("Backend game name missing");
            return;
        }

        if (currentBalance > 0.0 && amount > currentBalance) {
            showToast("Insufficient balance");
            return;
        }

        setLoading(true);
        resetBoard();

        final double betAmount = amount;
        final int selectedBoxes = boxesToOpen;

        new Thread(() -> {
            // Backend chooses opened indexes/multipliers; frontend only sends amount and box count.
            Object response = playerService.playMinesByGameName(backendGameName, betAmount, selectedBoxes);
            runOnUiThread(() -> handleMinesResponse(response));
        }).start();
    }

    private void handleMinesResponse(Object response) {
        // Successful Mines responses include every tile that should be revealed.
        if (!(response instanceof MinesPlayResponse)) {
            setLoading(false);
            showToast(response == null ? "Network error" : response.toString());
            showResult("Play failed", response == null ? "Network error" : response.toString());
            return;
        }

        MinesPlayResponse minesResponse = (MinesPlayResponse) response;
        if (minesResponse.getNewBalance() > 0.0 || minesResponse.isSuccess()) {
            currentBalance = minesResponse.getNewBalance();
            updateBalanceUI();
        }

        if (!minesResponse.isSuccess()) {
            setLoading(false);
            showToast(responseToMessage(minesResponse.getMessage()));
            showResult("Play failed", responseToMessage(minesResponse.getMessage()));
            return;
        }

        animateRevealOpenedTiles(minesResponse, () -> {
            // Show the final result only after the staged reveal animation ends.
            if (minesResponse.isHitMine()) {
                showResult("BOOM! You hit a mine",
                        String.format(Locale.US, "Payout: %.2f FUN", minesResponse.getPayout()));
            } else {
                showResult("All safe!",
                        String.format(Locale.US, "x%.2f - Payout: %.2f FUN",
                                minesResponse.getFinalMultiplier(), minesResponse.getPayout()));
            }
            setLoading(false);
        });
    }

    private void animateRevealOpenedTiles(MinesPlayResponse response, Runnable onComplete) {
        // Walk through backend-provided indexes in order, adding a small delay per reveal.
        int[] indexes = response.getOpenedIndexes();
        double[] multipliers = response.getOpenedMultipliers();

        if (indexes == null || multipliers == null) {
            onComplete.run();
            return;
        }

        int total = Math.min(indexes.length, multipliers.length);
        int[] completed = {0};
        int[] validCount = {0};

        for (int i = 0; i < total; i++) {
            int index = indexes[i];
            if (index >= 0 && index < tileContainers.length) {
                validCount[0]++;
            }
        }

        if (validCount[0] == 0) {
            onComplete.run();
            return;
        }

        for (int i = 0; i < indexes.length && i < multipliers.length; i++) {
            int index = indexes[i];
            if (index < 0 || index >= tileContainers.length) {
                continue;
            }

            double multiplier = multipliers[i];
            View tile = tileContainers[index];
            tile.setCameraDistance(9000f * getResources().getDisplayMetrics().density);
            tile.animate()
                    .rotationY(90f)
                    .setStartDelay(i * 120L)
                    .setDuration(130L)
                    .withEndAction(() -> {
                        if (multiplier == 0.0) {
                            revealMine(index);
                        } else {
                            revealSafe(index, multiplier);
                        }

                        tile.setRotationY(-90f);
                        tile.animate()
                                .rotationY(0f)
                                .setStartDelay(0L)
                                .setDuration(150L)
                                .withEndAction(() -> {
                                    completed[0]++;
                                    if (completed[0] == validCount[0]) {
                                        onComplete.run();
                                    }
                                })
                                .start();
                    })
                    .start();
        }
    }

    private void revealSafe(int index, double multiplier) {
        // Safe tiles show the multiplier returned for that specific backend index.
        tileContainers[index].setBackgroundResource(R.drawable.bg_mines_tile_safe);
        tileIcons[index].setImageResource(R.drawable.gold);
        tileIcons[index].setVisibility(View.VISIBLE);
        setIconLayout(index, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 46, 46, 5);
        tileTexts[index].setText(String.format(Locale.US, "x%.2f", multiplier));
        tileTexts[index].setTextColor(Color.rgb(202, 255, 77));
        tileTexts[index].setTextSize(14f);
        tileTexts[index].setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tileTexts[index].setPadding(0, 0, 0, dp(5));
    }

    private void revealMine(int index) {
        // A zero multiplier marks a mine hit in this frontend visualization.
        tileContainers[index].setBackgroundResource(R.drawable.bg_mines_tile_mine);
        tileIcons[index].setImageResource(R.drawable.mine);
        tileIcons[index].setVisibility(View.VISIBLE);
        setIconLayout(index, Gravity.CENTER, 56, 56, 0);
        tileTexts[index].setText("");
        tileTexts[index].setPadding(0, 0, 0, 0);

        Animation flash = AnimationUtils.loadAnimation(this, R.anim.mines_flash);
        tileContainers[index].startAnimation(flash);
    }

    private void resetBoard() {
        // Clear all per-round tile state before the next play.
        for (int i = 0; i < 10; i++) {
            tileContainers[i].clearAnimation();
            tileContainers[i].animate().cancel();
            tileContainers[i].setRotationY(0f);
            tileContainers[i].setBackgroundColor(Color.TRANSPARENT);
            tileIcons[i].setVisibility(View.GONE);
            setIconLayout(i, Gravity.CENTER, 46, 46, 0);
            tileTexts[i].setText("");
            tileTexts[i].setTextColor(Color.rgb(168, 255, 66));
            tileTexts[i].setTextSize(20f);
            tileTexts[i].setGravity(Gravity.CENTER);
            tileTexts[i].setPadding(0, 0, 0, 0);
        }

        resultPanel.setVisibility(View.GONE);
    }

    private void setIconLayout(int index, int gravity, int widthDp, int heightDp, int topMarginDp) {
        // Different result icons need different sizes/positions inside a tile.
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(widthDp), dp(heightDp));
        params.gravity = gravity;
        params.topMargin = dp(topMarginDp);
        tileIcons[index].setLayoutParams(params);
    }

    private void setLoading(boolean isLoading) {
        // Prevent duplicate plays while a backend request or reveal sequence is active.
        loading = isLoading;
        btnMinesBet.setEnabled(!isLoading);
        btnMinesBet.setText(isLoading ? "Playing..." : "BET");
    }

    private void showResult(String title, String details) {
        // Result panel stays hidden until a round finishes or fails.
        tvMinesResultTitle.setText(title);
        tvMinesResultDetails.setText(details);
        resultPanel.setVisibility(View.VISIBLE);
    }

    private void refreshBalanceFromBackend() {
        // Refresh current balance when the Activity did not receive a useful initial value.
        new Thread(() -> {
            Double balance = playerService.getCurrentBalance();
            if (balance != null) {
                runOnUiThread(() -> {
                    currentBalance = balance;
                    updateBalanceUI();
                });
            }
        }).start();
    }

    private void updateBoxesUI() {
        tvMinesBoxesValue.setText(String.valueOf(boxesToOpen));
    }

    private void updateBalanceUI() {
        tvMinesBalance.setText(String.format(Locale.US, "Balance: %.2f FUN", currentBalance));
    }

    private String buildSubtitle() {
        return String.format(
                Locale.US,
                "%s - %s - %s - %.2f to %.2f FUN",
                isBlank(providerName) ? "Provider" : providerName,
                isBlank(riskLevel) ? "RISK" : riskLevel.toUpperCase(Locale.US),
                isBlank(betCategory) ? "$" : betCategory,
                minBet,
                maxBet
        );
    }

    private double parseBetOrDefault(double fallback) {
        // Keep stepper buttons resilient when the bet field is empty or partially typed.
        try {
            String value = etMinesBet.getText().toString().trim();
            if (TextUtils.isEmpty(value)) {
                return fallback;
            }
            return Double.parseDouble(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private String formatMoney(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }

    private String responseToMessage(String message) {
        // Convert backend status codes into short UI strings.
        if ("INSUFFICIENT_FUNDS".equals(message)) {
            return "Insufficient balance";
        }
        if ("BET_OUTSIDE_GAME_LIMITS".equals(message)) {
            return "Invalid bet";
        }
        if ("INVALID_BOXES_TO_OPEN".equals(message)) {
            return "Invalid boxesToOpen";
        }
        if ("GAME_NOT_FOUND".equals(message) || "REPLICATE_GAME_NOT_FOUND".equals(message)) {
            return "Backend error: game not found";
        }
        if ("GAME_DISABLED".equals(message)) {
            return "Backend error: game disabled";
        }
        if ("FAILED_TO_GET_BALANCE".equals(message) || "FAILED_TO_UPDATE_BALANCE".equals(message)) {
            return "Backend error: balance update failed";
        }
        return TextUtils.isEmpty(message) ? "Backend error" : message;
    }

    private void animatePress(View view) {
        view.animate().cancel();
        view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(70)
                .withEndAction(() -> view.animate().scaleX(1f).scaleY(1f).setDuration(90).start())
                .start();
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void finish() {
        // Return the latest Mines balance to PlayerActivity, matching the other game screens.
        Intent data = new Intent();
        data.putExtra("updatedBalance", currentBalance);
        data.putExtra("ratedGameName", backendGameName);
        data.putExtra("newAverageRating", avgRating);
        setResult(RESULT_OK, data);
        super.finish();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
