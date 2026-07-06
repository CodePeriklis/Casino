package com.example.myfrouta;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.PlayerService;
import com.example.myfrouta.util.Constants;
import com.example.myfrouta.util.DiceMultiplierUtils;
import com.example.myfrouta.util.ReviewDialogHelper;
import com.example.myfrouta.view.DiceFaceView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import frout.Game;
import frout.Requests.PlayResponse;
//hi
// Dice one-shot screen: backend play() owns the result; this Activity only visualizes it.
public class DiceGameActivity extends AppCompatActivity {

    private TextView tvDiceTitle;
    private TextView tvDiceSubtitle;
    private TextView tvDiceAvgRating;
    private TextView tvDiceBalance;
    private TextView tvDiceOutcome;
    private TextView tvDiceBetAmount;
    private TextView tvDiceMessage;
    private DiceFaceView diceFaceLeft;
    private DiceFaceView diceFaceRight;

    private ImageButton btnDiceMinus;
    private ImageButton btnDicePlus;
    private TextView btnDiceRoll;
    private ImageButton btnDiceBack;
    private ImageButton btnDiceTrophy;
    private ImageButton btnDiceReview;

    private PlayerService playerService;
    private final Random visualRandom = new Random();

    private String backendGameName;
    private String displayGameName;
    private String providerName;
    private String riskLevel;
    private String betCategory;
    private int jackpotMultiplier;
    private int themeIndex;
    private double minBet;
    private double maxBet;
    private double currentBet;
    private double currentBalance;
    private double avgRating;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dice_game);

        bindViews();
        readIntentExtras();
        setupPlayerService();
        setupUi();
        setupClicks();
        if (currentBalance <= 0.0) {
            refreshBalanceFromBackend();
        }

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(displayGameName);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDiceMetadataFromBackend();
    }

    private void bindViews() {
        tvDiceTitle = findViewById(R.id.tvDiceTitle);
        tvDiceSubtitle = findViewById(R.id.tvDiceSubtitle);
        tvDiceAvgRating = findViewById(R.id.tvDiceAvgRating);
        tvDiceBalance = findViewById(R.id.tvDiceBalance);
        tvDiceOutcome = findViewById(R.id.tvDiceOutcome);
        tvDiceBetAmount = findViewById(R.id.tvDiceBetAmount);
        tvDiceMessage = findViewById(R.id.tvDiceMessage);
        diceFaceLeft = findViewById(R.id.diceFaceLeft);
        diceFaceRight = findViewById(R.id.diceFaceRight);

        btnDiceMinus = findViewById(R.id.btnDiceMinus);
        btnDicePlus = findViewById(R.id.btnDicePlus);
        btnDiceRoll = findViewById(R.id.btnDiceRoll);
        btnDiceBack = findViewById(R.id.btnDiceBack);
        btnDiceTrophy = findViewById(R.id.btnDiceTrophy);
        btnDiceReview = findViewById(R.id.btnDiceReview);
    }

    private void readIntentExtras() {
        Intent intent = getIntent();
        String gameName = intent.getStringExtra("gameName");

        backendGameName = intent.getStringExtra("backendGameName");
        if (isBlank(backendGameName)) {
            backendGameName = gameName;
        }

        displayGameName = normalizeDiceTitle(intent.getStringExtra("displayGameName"));
        if (isBlank(displayGameName)) {
            displayGameName = isBlank(backendGameName) ? "Dice" : normalizeDiceTitle(backendGameName);
        }

        providerName = intent.getStringExtra("providerName");
        riskLevel = intent.getStringExtra("riskLevel");
        betCategory = intent.getStringExtra("betCategory");
        minBet = intent.getDoubleExtra("minBet", 1.0);
        maxBet = intent.getDoubleExtra("maxBet", 100.0);
        jackpotMultiplier = intent.getIntExtra("jackpot", 0);
        themeIndex = intent.getIntExtra("themeIndex", 0);
        currentBalance = intent.getDoubleExtra("currentBalance", 0.0);
        avgRating = intent.getDoubleExtra("stars", 0.0);
        currentBet = minBet;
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
        tvDiceTitle.setText(displayGameName);
        tvDiceSubtitle.setText(buildSubtitle());
        updateAvgRatingUI();
        updateBalanceUI();
        updateBetUI();
        setDiceResult(1, 1, "Ready to roll");
        showMessage("Set your bet, then roll.");
    }

    private void setupClicks() {
        btnDiceBack.setOnClickListener(v -> animateButtonPress(v, this::finish));
        btnDiceTrophy.setOnClickListener(v -> {
            animateButtonPress(v);
            showMultiplierDialog();
        });

        btnDiceMinus.setOnClickListener(v -> {
            animateButtonPress(v);
            if (currentBet > minBet) {
                currentBet = Math.max(minBet, currentBet - 1.0);
                updateBetUI();
            }
        });

        btnDicePlus.setOnClickListener(v -> {
            animateButtonPress(v);
            if (currentBet < maxBet) {
                currentBet = Math.min(maxBet, currentBet + 1.0);
                updateBetUI();
            }
        });

        btnDiceRoll.setOnClickListener(v -> {
            animateButtonPress(v);
            performRoll();
        });

        btnDiceReview.setOnClickListener(v -> {
            animateButtonPress(v);
            ReviewDialogHelper.show(this, playerService, backendGameName, displayGameName,
                    newAverage -> {
                        avgRating = newAverage;
                        updateAvgRatingUI();
                    });
        });
    }

    private void updateAvgRatingUI() {
        tvDiceAvgRating.setText(String.format(Locale.US, "Average rating: %.1f/5", avgRating));
    }

    private String buildSubtitle() {
        String provider = isBlank(providerName) ? "-" : providerName;
        String risk = isBlank(riskLevel) ? "-" : riskLevel.toUpperCase(Locale.US);
        String category = isBlank(betCategory) ? "-" : betCategory;
        int jackpot = jackpotMultiplier > 0
                ? jackpotMultiplier
                : (int) DiceMultiplierUtils.forRiskLevel(riskLevel).getJackpotMultiplier();

        return String.format(
                Locale.US,
                "%s - %s - %s - %.2f to %.2f FUN - x%d",
                provider,
                risk,
                category,
                minBet,
                maxBet,
                jackpot
        );
    }

    private void performRoll() {
        double amount = currentBet;
        if (amount < minBet || amount > maxBet) {
            showMessage("Bet out of range");
            return;
        }
        if (isBlank(backendGameName)) {
            showMessage("Game not found");
            return;
        }

        setControlsEnabled(false);
        setDiceResult(1, 1, "Rolling...");
        tvDiceMessage.setText("Waiting for backend result...");
        animateDiceFaces();

        new Thread(() -> {
            Object response = playerService.playByGameName(backendGameName, amount);
            runOnUiThread(() -> handleRollResponse(response));
        }).start();
    }

    private void handleRollResponse(Object response) {
        if (!(response instanceof PlayResponse)) {
            showMessage(responseToMessage(response));
            setDiceResult(1, 1, "Roll failed");
            setControlsEnabled(true);
            return;
        }

        PlayResponse playResponse = (PlayResponse) response;
        if (!playResponse.isSuccess()) {
            showMessage(responseToMessage(playResponse));
            setDiceResult(1, 1, "Roll failed");
            setControlsEnabled(true);
            return;
        }

        int[] diceValues = diceValuesFor(playResponse);
        if (diceValues == null) {
            showMessage("Backend returned invalid dice index");
            setDiceResult(1, 1, "Roll failed");
            setControlsEnabled(true);
            return;
        }

        setDiceResult(
                diceValues[0],
                diceValues[1],
                outcomeLabelFor(playResponse, diceValues[0] + diceValues[1])
        );

        currentBalance = playResponse.getNewBalance();
        updateBalanceUI();
        showPlayMessage(playResponse);
        setControlsEnabled(true);
    }

    private int[] diceValuesFor(PlayResponse playResponse) {
        if (playResponse.isJackpot()) {
            return new int[]{6, 6};
        }

        List<int[]> combinations = diceCombinationsForIndex(playResponse.getSelectedIndex());
        if (combinations.isEmpty()) {
            return null;
        }

        return combinations.get(visualRandom.nextInt(combinations.size()));
    }

    private int[] diceValuesForIndex(int index) {
        List<int[]> combinations = diceCombinationsForIndex(index);
        return combinations.isEmpty() ? null : combinations.get(0);
    }

    private List<int[]> diceCombinationsForIndex(int index) {
        List<int[]> combinations = new ArrayList<>();
        if (index < 0 || index > 9) {
            return combinations;
        }

        int sum = index + 2;
        int left = (index / 2) + 1;
        int right = left + (index % 2);
        combinations.add(new int[]{left, right});

        for (int first = 1; first <= 6; first++) {
            for (int second = first; second <= 6; second++) {
                if (first + second == sum && (first != left || second != right)) {
                    combinations.add(new int[]{first, second});
                }
            }
        }

        return combinations;
    }

    private String outcomeLabelFor(PlayResponse playResponse, int sum) {
        if (playResponse.isJackpot()) {
            return "JACKPOT 12";
        }

        return String.format(
                Locale.US,
                "SUM %d - %s",
                sum,
                formatMultiplier(playResponse.getSelectedMultiplier())
        );
    }

    private void showPlayMessage(PlayResponse playResponse) {
        double payout = playResponse.getPayout();
        double multiplier = playResponse.isJackpot()
                ? playResponse.getJackpotMultiplier()
                : playResponse.getSelectedMultiplier();

        if (playResponse.isJackpot()) {
            showMessage(String.format(Locale.US, "Jackpot %s - %.2f FUN", formatMultiplier(multiplier), payout));
        } else if (payout > 0.0) {
            showMessage(String.format(Locale.US, "Payout %s - %.2f FUN", formatMultiplier(multiplier), payout));
        } else {
            showMessage(String.format(Locale.US, "No payout - %s", formatMultiplier(multiplier)));
        }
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

    private void refreshDiceMetadataFromBackend() {
        if (isBlank(backendGameName)) {
            return;
        }

        new Thread(() -> {
            List<Game> games = playerService.search(isBlank(providerName) ? null : providerName, null, null, null);
            Game freshGame = findGameByName(games, backendGameName);
            if (freshGame != null) {
                runOnUiThread(() -> applyFreshGameMetadata(freshGame));
            }
        }).start();
    }

    private Game findGameByName(List<Game> games, String name) {
        if (games == null || isBlank(name)) {
            return null;
        }

        for (Game game : games) {
            if (game != null && name.equals(game.getGameName())) {
                return game;
            }
        }

        return null;
    }

    private void applyFreshGameMetadata(Game game) {
        providerName = game.getProviderName();
        riskLevel = game.getRiskLevel();
        betCategory = game.getBetCategory();
        minBet = game.getMinbet();
        maxBet = game.getMaxbet();
        jackpotMultiplier = game.getJackpot();

        if (currentBet < minBet) {
            currentBet = minBet;
        } else if (currentBet > maxBet) {
            currentBet = maxBet;
        }

        tvDiceSubtitle.setText(buildSubtitle());
        updateBetUI();
    }

    private void showMultiplierDialog() {
        Dialog dialog = new Dialog(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(16), dp(18), dp(16));
        content.setBackground(createDialogBackground());

        TextView title = tableText("Dice payouts - " + safeRiskLabel(), 1f, true);
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        content.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        content.addView(tableHeaderRow());

        DiceMultiplierUtils.Profile profile = DiceMultiplierUtils.forRiskLevel(riskLevel);
        double[] multipliers = profile.getMultipliers();
        for (int index = 0; index < multipliers.length; index++) {
            String sum = String.valueOf(index + 2);
            for (int[] diceValues : diceCombinationsForIndex(index)) {
                content.addView(tableRow(diceValues, sum, formatMultiplier(multipliers[index])));
            }
        }

        content.addView(tableRow(
                new int[]{6, 6},
                "12",
                formatMultiplier(profile.getJackpotMultiplier()) + " JACKPOT"
        ));

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(false);
        scrollView.addView(content);
        dialog.setContentView(scrollView);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int maxWidth = getResources().getDisplayMetrics().widthPixels - dp(28);
            int maxHeight = Math.min(dp(640), getResources().getDisplayMetrics().heightPixels - dp(96));
            window.setLayout(Math.min(dp(400), maxWidth), maxHeight);
        }
    }

    private GradientDrawable createDialogBackground() {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.rgb(18, 35, 72), Color.rgb(7, 16, 40)}
        );
        background.setCornerRadius(dp(20));
        background.setStroke(dp(2), Color.rgb(245, 211, 106));
        return background;
    }

    private LinearLayout tableHeaderRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, dp(7));

        row.addView(tableText("Dice combination", 1.75f, true));
        row.addView(tableText("Sum", 0.6f, true));
        row.addView(tableText("Multiplier", 1.1f, true));
        return row;
    }

    private LinearLayout tableRow(int[] diceValues, String sum, String multiplier) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        row.addView(diceCombinationCell(diceValues[0], diceValues[1]));
        row.addView(tableText(sum, 0.6f, false));
        row.addView(tableText(multiplier, 1.1f, false));
        return row;
    }

    private LinearLayout diceCombinationCell(int leftValue, int rightValue) {
        LinearLayout cell = new LinearLayout(this);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.75f));
        cell.setGravity(Gravity.CENTER);
        cell.setOrientation(LinearLayout.HORIZONTAL);

        cell.addView(smallDice(leftValue));

        TextView plus = new TextView(this);
        plus.setText("+");
        plus.setTextColor(Color.WHITE);
        plus.setTextSize(15);
        plus.setTypeface(null, android.graphics.Typeface.BOLD);
        plus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams plusParams =
                new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
        plusParams.setMargins(dp(5), 0, dp(5), 0);
        cell.addView(plus, plusParams);

        cell.addView(smallDice(rightValue));
        return cell;
    }

    private DiceFaceView smallDice(int value) {
        DiceFaceView dice = new DiceFaceView(this);
        dice.setValue(value);
        dice.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        return dice;
    }

    private TextView tableText(String text, float weight, boolean header) {
        TextView cell = new TextView(this);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight));
        cell.setText(text);
        cell.setTextColor(header ? Color.rgb(245, 211, 106) : Color.WHITE);
        cell.setTextSize(header ? 12 : 13);
        cell.setTypeface(null, header ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        cell.setGravity(Gravity.CENTER);
        return cell;
    }

    private void updateBetUI() {
        tvDiceBetAmount.setText(String.format(Locale.US, "%.2f", currentBet));
    }

    private void updateBalanceUI() {
        tvDiceBalance.setText(String.format(Locale.US, "%.2f FUN", currentBalance));
    }

    private void setDiceResult(int leftValue, int rightValue, String label) {
        diceFaceLeft.setValue(leftValue);
        diceFaceRight.setValue(rightValue);
        tvDiceOutcome.setText(label);
    }

    private void setControlsEnabled(boolean enabled) {
        btnDiceRoll.setEnabled(enabled);
        btnDiceMinus.setEnabled(enabled);
        btnDicePlus.setEnabled(enabled);
        btnDiceRoll.setAlpha(enabled ? 1.0f : 0.55f);
        btnDiceMinus.setAlpha(enabled ? 1.0f : 0.55f);
        btnDicePlus.setAlpha(enabled ? 1.0f : 0.55f);
    }

    private void showMessage(String text) {
        tvDiceMessage.setText(text);
    }

    private void animateButtonPress(View button) {
        animateButtonPress(button, null);
    }

    private void animateButtonPress(View button, Runnable endAction) {
        button.animate().cancel();
        button.animate()
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(70)
                .withEndAction(() -> {
                    android.view.ViewPropertyAnimator restore = button.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(110);
                    if (endAction != null) {
                        restore.withEndAction(endAction);
                    }
                    restore.start();
                })
                .start();
    }

    private void animateDiceFaces() {
        AnimatorSet set = new AnimatorSet();
        set.playTogether(
                diceAnimator(diceFaceLeft, "scaleX", 0.88f, 1.08f, 1f),
                diceAnimator(diceFaceLeft, "scaleY", 0.88f, 1.08f, 1f),
                diceAnimator(diceFaceLeft, "rotation", -8f, 10f, 0f),
                diceAnimator(diceFaceRight, "scaleX", 0.88f, 1.08f, 1f),
                diceAnimator(diceFaceRight, "scaleY", 0.88f, 1.08f, 1f),
                diceAnimator(diceFaceRight, "rotation", 8f, -10f, 0f)
        );
        set.setDuration(420);
        set.setInterpolator(new AccelerateDecelerateInterpolator());
        set.start();
    }

    private ObjectAnimator diceAnimator(View target, String property, float... values) {
        return ObjectAnimator.ofFloat(target, property, values);
    }

    private String responseToMessage(Object response) {
        if (response == null) {
            return "Connection error";
        }

        if (response instanceof PlayResponse) {
            String message = ((PlayResponse) response).getMessage();
            return isBlank(message) ? "Roll failed" : message;
        }

        String text = String.valueOf(response).trim();
        if (text.isEmpty()) {
            return "Roll failed";
        }
        if (response instanceof Double) {
            return "Backend did not send dice result index";
        }
        if (text.length() > 48) {
            return text.substring(0, 48) + "...";
        }
        return text;
    }

    private String normalizeDiceTitle(String value) {
        if (isBlank(value)) {
            return value;
        }

        String normalized = value
                .replace("High-Low", "")
                .replace("High Low", "")
                .replace("HIGH-LOW", "")
                .replace("HIGH LOW", "")
                .trim();

        return isBlank(normalized) ? "Dice" : normalized;
    }

    private String safeRiskLabel() {
        return isBlank(riskLevel) ? "LOW" : riskLevel.toUpperCase(Locale.US);
    }

    private String formatMultiplier(double multiplier) {
        if (Math.abs(multiplier - Math.rint(multiplier)) < 0.0001) {
            return String.format(Locale.US, "x%.0f", multiplier);
        }

        return String.format(Locale.US, "x%.1f", multiplier);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finishWithResult();
        return true;
    }

    @Override
    public void finish() {
        finishWithResult();
        super.finish();
    }

    private void finishWithResult() {
        Intent data = new Intent();
        data.putExtra("updatedBalance", currentBalance);
        data.putExtra("ratedGameName", backendGameName);
        data.putExtra("newAverageRating", avgRating);
        setResult(RESULT_OK, data);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
