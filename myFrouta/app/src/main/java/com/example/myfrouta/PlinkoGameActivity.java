package com.example.myfrouta;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.PlayerService;
import com.example.myfrouta.util.Constants;
import com.example.myfrouta.util.ReviewDialogHelper;
import com.example.myfrouta.view.PlinkoBoardView;

import java.util.Locale;

import frout.Requests.PlayResponse;

// Plinko screen: sends one normal PlayRequest and visualizes the returned slot/jackpot outcome.
public class PlinkoGameActivity extends AppCompatActivity {

    private PlinkoBoardView plinkoBoardView;
    private TextView tvPlinkoTitle;
    private TextView tvPlinkoSubtitle;
    private TextView tvPlinkoAvgRating;
    private TextView tvPlinkoBalance;
    private TextView tvPlinkoResult;
    private TextView btnPlinkoBet;
    private EditText etPlinkoBet;
    private ImageButton btnPlinkoBack;
    private ImageButton btnPlinkoMinus;
    private ImageButton btnPlinkoPlus;
    private ImageButton btnPlinkoReview;

    private PlayerService playerService;
    private String backendGameName;
    private String displayGameName;
    private String providerName;
    private String riskLevel;
    private String betCategory;
    private double minBet;
    private double maxBet;
    private double currentBet;
    private double currentBalance;
    private double avgRating;
    private double[] multipliers;
    private int jackpotMultiplier;
    private boolean playing;
    // Stored while the board animation is running; shown only after the ball lands.
    private PlayResponse pendingResponse;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_plinko_game);

        bindViews();
        readIntentExtras();
        setupPlayerService();
        setupUi();
        setupClicks();

        if (currentBalance <= 0.0) {
            refreshBalanceFromBackend();
        }
    }

    private void bindViews() {
        // Bind all layout controls once so the rest of the Activity can work with fields.
        plinkoBoardView = findViewById(R.id.plinkoBoardView);
        tvPlinkoTitle = findViewById(R.id.tvPlinkoTitle);
        tvPlinkoSubtitle = findViewById(R.id.tvPlinkoSubtitle);
        tvPlinkoAvgRating = findViewById(R.id.tvPlinkoAvgRating);
        tvPlinkoBalance = findViewById(R.id.tvPlinkoBalance);
        tvPlinkoResult = findViewById(R.id.tvPlinkoResult);
        btnPlinkoBet = findViewById(R.id.btnPlinkoBet);
        etPlinkoBet = findViewById(R.id.etPlinkoBet);
        btnPlinkoBack = findViewById(R.id.btnPlinkoBack);
        btnPlinkoMinus = findViewById(R.id.btnPlinkoMinus);
        btnPlinkoPlus = findViewById(R.id.btnPlinkoPlus);
        btnPlinkoReview = findViewById(R.id.btnPlinkoReview);
    }

    private void readIntentExtras() {
        // PlayerActivity passes game metadata through Intent extras to avoid another search request.
        Intent intent = getIntent();
        String gameName = intent.getStringExtra("gameName");

        backendGameName = intent.getStringExtra("backendGameName");
        if (isBlank(backendGameName)) {
            backendGameName = gameName;
        }

        displayGameName = intent.getStringExtra("displayGameName");
        if (isBlank(displayGameName)) {
            displayGameName = isBlank(backendGameName) ? "PLINKO" : backendGameName;
        }

        providerName = intent.getStringExtra("providerName");
        riskLevel = intent.getStringExtra("riskLevel");
        betCategory = intent.getStringExtra("betCategory");
        minBet = intent.getDoubleExtra("minBet", 1.0);
        maxBet = intent.getDoubleExtra("maxBet", 100.0);
        currentBalance = intent.getDoubleExtra("currentBalance", 0.0);
        avgRating = intent.getDoubleExtra("stars", 0.0);
        jackpotMultiplier = intent.getIntExtra("jackpot", 0);
        multipliers = intent.getDoubleArrayExtra("multipliers");

        if (multipliers == null || multipliers.length < 10) {
            // Fallbacks keep the screen usable if older backend data lacks multiplier arrays.
            multipliers = fallbackMultipliersForRisk(riskLevel);
        }
        if (jackpotMultiplier <= 0) {
            jackpotMultiplier = fallbackJackpotForRisk(riskLevel);
        }

        currentBet = initialBet();
    }

    private void setupPlayerService() {
        String currentPlayerId = getIntent().getStringExtra("PLAYER_ID");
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
        // Configure the custom board with the same values the backend uses for payout.
        tvPlinkoTitle.setText("PLINKO");
        tvPlinkoSubtitle.setText(buildSubtitle());
        updateAvgRatingUI();
        plinkoBoardView.setBoardValues(multipliers, jackpotMultiplier);
        plinkoBoardView.setOnDropFinishedListener(this::showPendingOutcome);
        updateBalanceUI();
        updateBetUI();
        showResult("Set your bet and drop.");
    }

    private void updateAvgRatingUI() {
        tvPlinkoAvgRating.setText(String.format(Locale.US, "Average rating: %.1f/5", avgRating));
    }

    private void setupClicks() {
        // Bet step buttons edit the same input field used by the BET action.
        btnPlinkoBack.setOnClickListener(v -> finish());

        btnPlinkoReview.setOnClickListener(v -> {
            animateButtonPress(v);
            ReviewDialogHelper.show(this, playerService, backendGameName, displayGameName,
                    newAverage -> {
                        avgRating = newAverage;
                        updateAvgRatingUI();
                    });
        });

        btnPlinkoMinus.setOnClickListener(v -> {
            animateButtonPress(v);
            double value = readBetOrFallback();
            value = Math.max(minBet, value - 1.0);
            currentBet = value;
            updateBetUI();
        });

        btnPlinkoPlus.setOnClickListener(v -> {
            animateButtonPress(v);
            double value = readBetOrFallback();
            value = Math.min(maxBet, value + 1.0);
            currentBet = value;
            updateBetUI();
        });

        btnPlinkoBet.setOnClickListener(v -> {
            animateButtonPress(v);
            performBet();
        });
    }

    private void performBet() {
        // Avoid overlapping drops or duplicate socket requests.
        if (playing) {
            return;
        }

        if (isBlank(backendGameName)) {
            showToast("Game not found.");
            return;
        }

        String betText = etPlinkoBet.getText().toString().trim();
        if (TextUtils.isEmpty(betText)) {
            showToast("Enter bet amount.");
            return;
        }

        double amount;
        try {
            // The backend expects a numeric bet amount, so parse and validate before sending.
            amount = Double.parseDouble(betText);
        } catch (NumberFormatException e) {
            showToast("Invalid bet amount.");
            return;
        }

        if (amount <= 0.0) {
            showToast("Bet must be positive.");
            return;
        }
        if (amount < minBet) {
            showToast(String.format(Locale.US, "Minimum bet is %.2f FUN.", minBet));
            return;
        }
        if (amount > maxBet) {
            showToast(String.format(Locale.US, "Maximum bet is %.2f FUN.", maxBet));
            return;
        }

        currentBet = amount;
        setControlsEnabled(false);
        showResult("Checking balance...");
        plinkoBoardView.resetBall();

        new Thread(() -> {
            // First check balance through the normal player service path.
            Double balanceBeforeBet = playerService.getCurrentBalance();

            if (balanceBeforeBet == null) {
                runOnUiThread(() -> handlePlayFailure("Network error."));
                return;
            }

            if (balanceBeforeBet < amount) {
                runOnUiThread(() -> {
                    currentBalance = balanceBeforeBet;
                    updateBalanceUI();
                    handlePlayFailure("Insufficient balance.");
                });
                return;
            }

            Object response = playerService.playPlinkoByGameName(backendGameName, amount);

            // Plinko requires selectedIndex/jackpot metadata, so it expects the typed PlayResponse.
            if (!(response instanceof PlayResponse)) {
                runOnUiThread(() -> handlePlayFailure(responseToMessage(response)));
                return;
            }

            PlayResponse playResponse = (PlayResponse) response;
            if (!playResponse.isSuccess()) {
                runOnUiThread(() -> handlePlayFailure(responseToMessage(playResponse)));
                return;
            }

            if (!playResponse.isJackpot()
                    && (playResponse.getSelectedIndex() < 0 || playResponse.getSelectedIndex() >= 10)) {
                runOnUiThread(() -> handlePlayFailure("Invalid selected slot from backend."));
                return;
            }

            runOnUiThread(() -> startResultAnimation(playResponse));
        }).start();
    }

    private void startResultAnimation(PlayResponse response) {
        // The backend result is known now; animation only visualizes it.
        pendingResponse = response;
        playing = true;
        setControlsEnabled(false);

        if (response.isJackpot()) {
            showResult("Jackpot path...");
            plinkoBoardView.startJackpotDrop();
        } else {
            showResult("Dropping...");
            plinkoBoardView.startDropToSlot(response.getSelectedIndex());
        }
    }

    private void showPendingOutcome() {
        // Reveal payout/balance after the ball finishes moving.
        if (pendingResponse == null) {
            setControlsEnabled(true);
            return;
        }

        PlayResponse response = pendingResponse;
        pendingResponse = null;

        currentBalance = response.getNewBalance();
        updateBalanceUI();

        if (response.isJackpot()) {
            showResult(String.format(
                    Locale.US,
                    "JACKPOT! %s | Payout: %.2f FUN | New Balance: %.2f FUN",
                    formatMultiplier(response.getJackpotMultiplier()),
                    response.getPayout(),
                    response.getNewBalance()
            ));
        } else {
            showResult(String.format(
                    Locale.US,
                    "You won %s | Payout: %.2f FUN | New Balance: %.2f FUN",
                    formatMultiplier(response.getSelectedMultiplier()),
                    response.getPayout(),
                    response.getNewBalance()
            ));
        }

        playing = false;
        setControlsEnabled(true);
    }

    private void handlePlayFailure(String message) {
        // Reset UI state after validation, network, or backend errors.
        playing = false;
        pendingResponse = null;
        showResult(message);
        setControlsEnabled(true);
    }

    private void refreshBalanceFromBackend() {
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

    private void setControlsEnabled(boolean enabled) {
        // Lock controls during request + animation so a second bet cannot overlap the first.
        btnPlinkoBet.setEnabled(enabled);
        btnPlinkoMinus.setEnabled(enabled);
        btnPlinkoPlus.setEnabled(enabled);
        etPlinkoBet.setEnabled(enabled);
        float alpha = enabled ? 1f : 0.55f;
        btnPlinkoBet.setAlpha(alpha);
        btnPlinkoMinus.setAlpha(alpha);
        btnPlinkoPlus.setAlpha(alpha);
    }

    private void updateBalanceUI() {
        tvPlinkoBalance.setText(String.format(Locale.US, "Balance: %.2f FUN", currentBalance));
    }

    private void updateBetUI() {
        etPlinkoBet.setText(String.format(Locale.US, "%.2f", currentBet));
        etPlinkoBet.setSelection(etPlinkoBet.getText().length());
    }

    private void showResult(String message) {
        tvPlinkoResult.setText(message);
    }

    private String buildSubtitle() {
        String provider = isBlank(providerName) ? "-" : providerName;
        String risk = isBlank(riskLevel) ? "-" : riskLevel.toUpperCase(Locale.US);
        String category = isBlank(betCategory) ? "-" : betCategory;

        return String.format(
                Locale.US,
                "%s - %s - %s - %.2f to %.2f FUN - JACKPOT x%d",
                provider,
                risk,
                category,
                minBet,
                maxBet,
                jackpotMultiplier
        );
    }

    private double initialBet() {
        double fallback = minBet > 0.0 ? minBet : 1.0;
        if (maxBet > 0.0) {
            return Math.min(Math.max(fallback, minBet), maxBet);
        }
        return fallback;
    }

    private double readBetOrFallback() {
        String text = etPlinkoBet.getText().toString().trim();
        if (text.isEmpty()) {
            return currentBet;
        }

        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return currentBet;
        }
    }

    private double[] fallbackMultipliersForRisk(String risk) {
        // Mirrors backend risk defaults for display only; payout still comes from the backend.
        if ("low".equalsIgnoreCase(risk)) {
            return new double[]{0.0, 0.0, 0.0, 0.1, 0.5, 1.0, 1.1, 1.3, 2.0, 2.5};
        }
        if ("high".equalsIgnoreCase(risk)) {
            return new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 6.5};
        }
        return new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5};
    }

    private int fallbackJackpotForRisk(String risk) {
        if ("low".equalsIgnoreCase(risk)) {
            return 10;
        }
        if ("high".equalsIgnoreCase(risk)) {
            return 40;
        }
        return 20;
    }

    private String formatMultiplier(double multiplier) {
        if (Math.abs(multiplier - Math.rint(multiplier)) < 0.0001) {
            return String.format(Locale.US, "x%.0f", multiplier);
        }
        return String.format(Locale.US, "x%.1f", multiplier);
    }

    private String responseToMessage(Object response) {
        // Convert raw network/protocol responses into short messages for the banner.
        if (response == null) {
            return "Network error.";
        }
        if (response instanceof PlayResponse) {
            String message = ((PlayResponse) response).getMessage();
            return isBlank(message) ? "Backend returned failure." : message;
        }

        String text = String.valueOf(response).trim();
        if ("Insufficient funds!".equalsIgnoreCase(text)
                || "INSUFFICIENT_FUNDS".equalsIgnoreCase(text)) {
            return "Insufficient balance.";
        }
        if ("BET_OUTSIDE_GAME_LIMITS".equalsIgnoreCase(text)) {
            return "Bet outside game limits.";
        }
        if (text.length() > 72) {
            return text.substring(0, 72) + "...";
        }
        return text.isEmpty() ? "Backend returned failure." : text;
    }

    private void animateButtonPress(View button) {
        button.animate().cancel();
        button.animate()
                .scaleX(0.94f)
                .scaleY(0.94f)
                .setDuration(70)
                .withEndAction(() ->
                        button.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(110)
                                .start()
                )
                .start();
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void finish() {
        // Return the latest balance to PlayerActivity so the dashboard stays current.
        Intent data = new Intent();
        data.putExtra("updatedBalance", currentBalance);
        data.putExtra("ratedGameName", backendGameName);
        data.putExtra("newAverageRating", avgRating);
        setResult(RESULT_OK, data);
        super.finish();
    }

    @Override
    protected void onDestroy() {
        plinkoBoardView.setOnDropFinishedListener(null);
        super.onDestroy();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
