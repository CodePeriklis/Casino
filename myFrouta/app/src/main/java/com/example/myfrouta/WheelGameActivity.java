package com.example.myfrouta;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.PlayerService;
import com.example.myfrouta.util.Constants;
import com.example.myfrouta.util.ReviewDialogHelper;
import com.example.myfrouta.view.WheelView;

import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import frout.Requests.PlayResponse;

// Wheel game screen: spins the visual wheel while the shared backend play flow decides payout.
public class WheelGameActivity extends AppCompatActivity {

    private static final long WHEEL_SPIN_DURATION_MS = 2200L;

    private static final Pattern BALANCE_PATTERN =
            Pattern.compile("New Balance\\s*=\\s*([0-9]+(?:\\.[0-9]+)?)");

    private WheelView wheelView;
    private TextView tvWheelTitle, tvWheelSubtitle, tvWheelAvgRating, tvWheelBalance, tvWheelBetAmount, tvWheelMessage;
    private ImageButton btnWheelSpin, btnWheelBack, btnWheelMinus, btnWheelPlus, btnWheelReview;

    private PlayerService playerService;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private String backendGameName;
    private String displayGameName;
    private String providerName;
    private String riskLevel;
    private String betCategory;
    private double[] wheelMultipliers;

    private double minBet;
    private double maxBet;
    private double currentBet;
    private double currentBalance;
    private double avgRating;
    private int jackpotMultiplier;

    private boolean spinFinished = false;
    private boolean backendFinished = false;
    private double pendingStartingBalance = 0.0;
    private double pendingPayout = 0.0;
    private double pendingBalance = 0.0;
    private String pendingErrorMessage = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wheel_game);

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
        // Cache XML views once so the spin flow can update them without repeated lookups.
        wheelView = findViewById(R.id.wheelView);
        tvWheelTitle = findViewById(R.id.tvWheelTitle);
        tvWheelSubtitle = findViewById(R.id.tvWheelSubtitle);
        tvWheelAvgRating = findViewById(R.id.tvWheelAvgRating);
        tvWheelBalance = findViewById(R.id.tvWheelBalance);
        tvWheelBetAmount = findViewById(R.id.tvWheelBetAmount);
        tvWheelMessage = findViewById(R.id.tvWheelMessage);

        btnWheelSpin = findViewById(R.id.btnWheelSpin);
        btnWheelBack = findViewById(R.id.btnWheelBack);
        btnWheelMinus = findViewById(R.id.btnWheelMinus);
        btnWheelPlus = findViewById(R.id.btnWheelPlus);
        btnWheelReview = findViewById(R.id.btnWheelReview);
    }

    private void readIntentExtras() {
        // PlayerActivity passes the exact backend game name plus display metadata for this screen.
        Intent intent = getIntent();

        String gameName = intent.getStringExtra("gameName");

        backendGameName = intent.getStringExtra("backendGameName");
        if (isBlank(backendGameName)) {
            backendGameName = gameName;
        }

        displayGameName = intent.getStringExtra("displayGameName");
        if (isBlank(displayGameName)) {
            displayGameName = isBlank(backendGameName) ? "Lucky Wheel" : backendGameName;
        }

        providerName = intent.getStringExtra("providerName");
        riskLevel = intent.getStringExtra("riskLevel");
        betCategory = intent.getStringExtra("betCategory");
        jackpotMultiplier = intent.getIntExtra("jackpot", 0);
        wheelMultipliers = intent.getDoubleArrayExtra("multipliers");

        minBet = intent.getDoubleExtra("minBet", 1.0);
        maxBet = intent.getDoubleExtra("maxBet", 100.0);
        currentBalance = intent.getDoubleExtra("currentBalance", 0.0);
        avgRating = intent.getDoubleExtra("stars", 0.0);
        currentBet = minBet;
    }

    private void setupPlayerService() {
        // Use the same TCP PlayerService as the rest of the frontend games.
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
        // Multipliers are rendered by WheelView; backend still owns the final selected outcome.
        tvWheelTitle.setText(displayGameName);
        wheelView.setWheelValues(wheelMultipliers, jackpotMultiplier);
        tvWheelSubtitle.setText(buildSubtitle());
        updateAvgRatingUI();
        updateBalanceUI();
        updateBetUI();
    }

    private void updateAvgRatingUI() {
        tvWheelAvgRating.setText(String.format(Locale.US, "Average rating: %.1f/5", avgRating));
    }

    private void setupClicks() {
        // Keep bet controls local and bounded by the backend-provided min/max values.
        btnWheelBack.setOnClickListener(v -> finish());

        btnWheelMinus.setOnClickListener(v -> {
            animateButtonPress(v);
            if (currentBet > minBet) {
                currentBet = Math.max(minBet, currentBet - 1.0);
                updateBetUI();
            }
        });

        btnWheelPlus.setOnClickListener(v -> {
            animateButtonPress(v);
            if (currentBet < maxBet) {
                currentBet = Math.min(maxBet, currentBet + 1.0);
                updateBetUI();
            }
        });

        btnWheelSpin.setOnClickListener(v -> {
            animateButtonPress(v);
            performSpin();
        });

        btnWheelReview.setOnClickListener(v -> {
            animateButtonPress(v);
            ReviewDialogHelper.show(this, playerService, backendGameName, displayGameName,
                    newAverage -> {
                        avgRating = newAverage;
                        updateAvgRatingUI();
                    });
        });
    }

    private void performSpin() {
        // Validate locally, then ask the backend to perform one normal play request.
        if (isBlank(backendGameName)) {
            showMessage("Game not found");
            return;
        }

        double amount = currentBet;

        if (amount < minBet || amount > maxBet) {
            showMessage("Bet out of range");
            return;
        }

        setWheelControlsEnabled(false);
        showMessage("Checking balance...");

        spinFinished = false;
        backendFinished = false;
        pendingStartingBalance = currentBalance;
        pendingPayout = 0.0;
        pendingBalance = currentBalance;
        pendingErrorMessage = null;

        new Thread(() -> {
            // Balance is checked before and after play so older response formats still work.
            Double balanceBeforeSpin = playerService.getCurrentBalance();

            if (balanceBeforeSpin == null) {
                runOnUiThread(() -> {
                    pendingErrorMessage = "FAILED_TO_GET_BALANCE";
                    backendFinished = true;
                    spinFinished = true;
                    applySpinOutcomeIfReady(amount);
                });
                return;
            }

            if (balanceBeforeSpin < amount) {
                runOnUiThread(() -> {
                    currentBalance = balanceBeforeSpin;
                    updateBalanceUI();
                    showMessage("Insufficient funds");
                    setWheelControlsEnabled(true);
                });
                return;
            }

            Object response = playerService.playByGameName(backendGameName, amount);
            Double latestBalance = playerService.getCurrentBalance();

            runOnUiThread(() -> {
                currentBalance = balanceBeforeSpin;
                updateBalanceUI();

                prepareSpinOutcome(amount, balanceBeforeSpin, response, latestBalance);
                backendFinished = true;

                if (pendingErrorMessage != null) {
                    spinFinished = true;
                    applySpinOutcomeIfReady(amount);
                    return;
                }

                currentBalance = Math.max(0.0, balanceBeforeSpin - amount);
                updateBalanceUI();
                showMessage(String.format(Locale.US, "Bet -%.2f FUN | Spinning...", amount));
                startWheelAnimation(amount);
            });
        }).start();
    }

    private void startWheelAnimation(double amount) {
        // Rotate to the visual segment that matches the multiplier implied by the backend payout.
        double multiplier = amount > 0.0 ? pendingPayout / amount : 0.0;
        float targetRotation = wheelView.rotationForMultiplier(
                multiplier,
                wheelView.getRotation(),
                random
        );

        ObjectAnimator spinAnimator = ObjectAnimator.ofFloat(
                wheelView,
                "rotation",
                wheelView.getRotation(),
                targetRotation
        );
        spinAnimator.setDuration(WHEEL_SPIN_DURATION_MS);
        spinAnimator.setInterpolator(new DecelerateInterpolator());
        spinAnimator.start();

        handler.postDelayed(() -> {
            spinFinished = true;
            applySpinOutcomeIfReady(amount);
        }, WHEEL_SPIN_DURATION_MS);
    }

    private void prepareSpinOutcome(double amount, double balanceBeforeSpin, Object response, Double latestBalance) {
        // Store the backend result until the wheel animation finishes.
        pendingStartingBalance = balanceBeforeSpin;

        if (response == null) {
            pendingErrorMessage = responseToMessage(null);
            pendingBalance = balanceBeforeSpin;
            pendingPayout = 0.0;
            return;
        }

        Double responseBalance = extractBalanceOrNull(response);

        if (responseBalance == null && latestBalance == null) {
            pendingErrorMessage = responseToMessage(response);
            pendingBalance = balanceBeforeSpin;
            pendingPayout = 0.0;
            return;
        }

        if (responseBalance == null && isErrorLikeResponse(response)) {
            pendingErrorMessage = responseToMessage(response);
            pendingBalance = balanceBeforeSpin;
            pendingPayout = 0.0;
            return;
        }

        double newBalance = responseBalance != null ? responseBalance : latestBalance;
        Double responsePayout = extractPayoutOrNull(response);
        double payout = responsePayout != null
                ? responsePayout
                : newBalance - (balanceBeforeSpin - amount);

        if (Math.abs(payout) < 0.0001) {
            payout = 0.0;
        }

        payout = Math.max(0.0, payout);

        pendingBalance = newBalance;
        pendingPayout = payout;
        pendingErrorMessage = null;
    }

    private void applySpinOutcomeIfReady(double amount) {
        // Final UI is shown only when both the network request and the animation have completed.
        if (!spinFinished || !backendFinished) {
            return;
        }

        if (pendingErrorMessage != null) {
            showMessage(pendingErrorMessage);
            setWheelControlsEnabled(true);
            return;
        }

        currentBalance = pendingBalance;
        updateBalanceUI();

        double ratio = amount > 0 ? pendingPayout / amount : 0.0;
        double netChange = pendingBalance - pendingStartingBalance;

        if (pendingPayout <= 0.0) {
            showMessage(String.format(Locale.US, "NO WIN | -%.2f FUN", amount));
        } else if (Math.abs(netChange) < 0.0001) {
            showMessage(String.format(Locale.US, "BREAK EVEN x%.2f", ratio));
        } else if (netChange > 0.0) {
            showMessage(String.format(Locale.US, "WIN x%.2f | +%.2f FUN", ratio, netChange));
        } else {
            showMessage(String.format(Locale.US, "PAYOUT x%.2f | -%.2f FUN", ratio, Math.abs(netChange)));
        }

        setWheelControlsEnabled(true);
    }

    private String buildSubtitle() {
        // Compact game metadata shown below the title.
        String provider = isBlank(providerName) ? "-" : providerName;
        String risk = isBlank(riskLevel) ? "-" : riskLevel.toUpperCase(Locale.US);
        String category = isBlank(betCategory) ? "-" : betCategory;

        if (jackpotMultiplier > 0) {
            return String.format(
                    Locale.US,
                    "%s - %s - %s - %.2f to %.2f FUN - x%d",
                    provider,
                    risk,
                    category,
                    minBet,
                    maxBet,
                    jackpotMultiplier
            );
        }

        return String.format(
                Locale.US,
                "%s - %s - %s - %.2f to %.2f FUN",
                provider,
                risk,
                category,
                minBet,
                maxBet
        );
    }

    private void refreshBalanceFromBackend() {
        // Used when the Activity starts without a reliable current balance in the Intent.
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

    private void updateBalanceUI() {
        tvWheelBalance.setText(String.format(Locale.US, "%.2f FUN", currentBalance));
    }

    private void updateBetUI() {
        tvWheelBetAmount.setText(String.format(Locale.US, "%.2f", currentBet));
    }

    private void showMessage(String message) {
        tvWheelMessage.setText(message);
    }

    private void setWheelControlsEnabled(boolean enabled) {
        btnWheelSpin.setEnabled(enabled);
        btnWheelMinus.setEnabled(enabled);
        btnWheelPlus.setEnabled(enabled);
    }

    private void animateButtonPress(View button) {
        button.animate().cancel();
        button.animate()
                .scaleX(0.92f)
                .scaleY(0.92f)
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

    private Double extractBalanceOrNull(Object response) {
        // Accept typed PlayResponse, legacy Double, or old text responses during transition.
        if (response == null) {
            return null;
        }

        if (response instanceof PlayResponse) {
            PlayResponse playResponse = (PlayResponse) response;
            return playResponse.isSuccess() ? playResponse.getNewBalance() : null;
        }

        if (response instanceof Double) {
            return (Double) response;
        }

        Matcher matcher = BALANCE_PATTERN.matcher(String.valueOf(response));
        if (matcher.find()) {
            try {
                return Double.parseDouble(matcher.group(1));
            } catch (Exception ignored) {
                return null;
            }
        }

        return null;
    }

    private Double extractPayoutOrNull(Object response) {
        // Newer backend responses provide payout directly, avoiding fragile balance math.
        if (response instanceof PlayResponse) {
            PlayResponse playResponse = (PlayResponse) response;
            return playResponse.isSuccess() ? playResponse.getPayout() : null;
        }
        return null;
    }

    private boolean isErrorLikeResponse(Object response) {
        // Anything without balance data and not a simple Double is treated as a failed play.
        if (response == null || response instanceof Double) {
            return false;
        }

        if (response instanceof PlayResponse) {
            return !((PlayResponse) response).isSuccess();
        }

        return extractBalanceOrNull(response) == null;
    }

    private String responseToMessage(Object response) {
        // Convert backend/transport failures into short messages suitable for the status label.
        if (response == null) {
            return "Connection error";
        }

        if (response instanceof PlayResponse) {
            PlayResponse playResponse = (PlayResponse) response;
            String message = playResponse.getMessage();
            return isBlank(message) ? "Spin failed" : message;
        }

        String text = String.valueOf(response).trim();
        if (text.isEmpty()) {
            return "Spin failed";
        }

        if (text.length() > 48) {
            return text.substring(0, 48) + "...";
        }

        return text;
    }

    @Override
    public void finish() {
        // Return the latest balance to PlayerActivity so the list screen stays in sync.
        Intent data = new Intent();
        data.putExtra("updatedBalance", currentBalance);
        data.putExtra("ratedGameName", backendGameName);
        data.putExtra("newAverageRating", avgRating);
        setResult(RESULT_OK, data);
        super.finish();
    }

    @Override
    protected void onDestroy() {
        // Cancel delayed spin callbacks when the Activity is closing.
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
