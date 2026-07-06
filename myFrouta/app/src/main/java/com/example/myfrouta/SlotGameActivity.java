package com.example.myfrouta;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.PlayerService;
import com.example.myfrouta.util.Constants;
import com.example.myfrouta.util.ReviewDialogHelper;

import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import frout.Requests.PlayResponse;

// Slot game screen: runs reel animations while backend PlayResponse decides payout and balance.
public class SlotGameActivity extends AppCompatActivity {

    private static final Pattern BALANCE_PATTERN =
            Pattern.compile("New Balance\\s*=\\s*([0-9]+(?:\\.[0-9]+)?)");

    private static final double EPSILON = 0.01;
    private static final int[] ALL_SYMBOLS = {
            R.drawable.apple_red,
            R.drawable.apple_green,
            R.drawable.gem_1_green,
            R.drawable.gem_1_blue,
            R.drawable.gem_1_purple,
            R.drawable.gem_2_blue,
            R.drawable.gem_2_purple
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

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
    private int jackpotMultiplier;

    private TextView tvSlotTitle;
    private TextView tvSlotSubtitle;
    private TextView tvSlotAvgRating;
    private TextView tvSlotBalance;
    private TextView tvSlotBetAmount;
    private TextView tvSlotMessage;
    private View btnSlotSpin;
    private View slotLeverKnob;
    private ImageButton btnSlotBack;
    private ImageButton btnSlotPaytable;
    private ImageButton btnSlotMinus;
    private ImageButton btnSlotPlus;
    private ImageButton btnSlotReview;
    private ImageView reelLeft;
    private ImageView reelCenter;
    private ImageView reelRight;
    private ImageView reelTopLeft;
    private ImageView reelTopCenter;
    private ImageView reelTopRight;
    private ImageView reelBottomLeft;
    private ImageView reelBottomCenter;
    private ImageView reelBottomRight;

    private boolean spinning;
    private boolean leverAnimating;

    private final Runnable spinTicker = new Runnable() {
        @Override
        public void run() {
            // While waiting for the backend, cycle fake symbols to create the spin illusion.
            if (!spinning) {
                return;
            }

            setIllusionReelSymbols();
            setReelSymbols(randomMixedSymbols());
            handler.postDelayed(this, 120L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_slot_game);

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

    private void bindViews() {
        // Bind the main reel row, preview rows, controls, and status labels.
        tvSlotTitle = findViewById(R.id.tvSlotTitle);
        tvSlotSubtitle = findViewById(R.id.tvSlotSubtitle);
        tvSlotAvgRating = findViewById(R.id.tvSlotAvgRating);
        tvSlotBalance = findViewById(R.id.tvSlotBalance);
        tvSlotBetAmount = findViewById(R.id.tvSlotBetAmount);
        tvSlotMessage = findViewById(R.id.tvSlotMessage);
        btnSlotSpin = findViewById(R.id.btnSlotSpin);
        slotLeverKnob = findViewById(R.id.slotLeverKnob);
        btnSlotBack = findViewById(R.id.btnSlotBack);
        btnSlotPaytable = findViewById(R.id.btnSlotPaytable);
        btnSlotMinus = findViewById(R.id.btnSlotMinus);
        btnSlotPlus = findViewById(R.id.btnSlotPlus);
        btnSlotReview = findViewById(R.id.btnSlotReview);
        reelLeft = findViewById(R.id.reelLeft);
        reelCenter = findViewById(R.id.reelCenter);
        reelRight = findViewById(R.id.reelRight);
        reelTopLeft = findViewById(R.id.reelTopLeft);
        reelTopCenter = findViewById(R.id.reelTopCenter);
        reelTopRight = findViewById(R.id.reelTopRight);
        reelBottomLeft = findViewById(R.id.reelBottomLeft);
        reelBottomCenter = findViewById(R.id.reelBottomCenter);
        reelBottomRight = findViewById(R.id.reelBottomRight);
    }

    private void readIntentExtras() {
        // PlayerActivity provides the backend game name and display metadata.
        Intent intent = getIntent();
        String gameName = intent.getStringExtra("gameName");

        backendGameName = intent.getStringExtra("backendGameName");
        if (isBlank(backendGameName)) {
            backendGameName = gameName;
        }

        displayGameName = intent.getStringExtra("displayGameName");
        if (isBlank(displayGameName)) {
            displayGameName = isBlank(backendGameName) ? FruitSlotTheme.DISPLAY_GAME_NAME : backendGameName;
        }

        providerName = intent.getStringExtra("providerName");
        riskLevel = intent.getStringExtra("riskLevel");
        betCategory = intent.getStringExtra("betCategory");
        minBet = intent.getDoubleExtra("minBet", 1.0);
        maxBet = intent.getDoubleExtra("maxBet", 100.0);
        jackpotMultiplier = intent.getIntExtra("jackpot", 0);
        currentBalance = intent.getDoubleExtra("currentBalance", 0.0);
        avgRating = intent.getDoubleExtra("stars", 0.0);
        currentBet = initialBet();
    }

    private void setupPlayerService() {
        // Slots use the same TCP PlayerService path as the other one-shot games.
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
        // Seed the reels with a neutral visible result before any spin happens.
        tvSlotTitle.setText(displayGameName);
        tvSlotSubtitle.setText(buildSubtitle());
        updateAvgRatingUI();
        updateBalanceUI();
        updateBetUI();
        setReelSymbols(symbolsForMultiplier(1.0));
        setIllusionReelSymbols();
        showMessage("Set your bet and spin.");
    }

    private void updateAvgRatingUI() {
        tvSlotAvgRating.setText(String.format(Locale.US, "Average rating: %.1f/5", avgRating));
    }

    private void setupClicks() {
        // Bet controls are local convenience controls bounded by minBet/maxBet.
        btnSlotBack.setOnClickListener(v -> finish());

        btnSlotReview.setOnClickListener(v -> {
            animateButtonPress(v);
            ReviewDialogHelper.show(this, playerService, backendGameName, displayGameName,
                    newAverage -> {
                        avgRating = newAverage;
                        updateAvgRatingUI();
                    });
        });
        btnSlotPaytable.setOnClickListener(v -> {
            animateButtonPress(v);
            showWinningConditionsPopup();
        });

        btnSlotMinus.setOnClickListener(v -> {
            animateButtonPress(v);
            if (currentBet > minBet) {
                currentBet = Math.max(minBet, currentBet - 1.0);
                updateBetUI();
            }
        });

        btnSlotPlus.setOnClickListener(v -> {
            animateButtonPress(v);
            if (currentBet < maxBet) {
                currentBet = Math.min(maxBet, currentBet + 1.0);
                updateBetUI();
            }
        });

        btnSlotSpin.setOnClickListener(v -> animateLeverAndSpin());
    }

    private void animateLeverAndSpin() {
        if (leverAnimating || !btnSlotSpin.isEnabled()) {
            return;
        }

        leverAnimating = true;
        slotLeverKnob.animate().cancel();
        slotLeverKnob.animate()
                .translationY(dp(34))
                .setDuration(130L)
                .withEndAction(() ->
                        slotLeverKnob.animate()
                                .translationY(0f)
                                .setDuration(180L)
                                .withEndAction(() -> {
                                    leverAnimating = false;
                                    performSpin();
                                })
                                .start()
                )
                .start();
    }

    private void performSpin() {
        // Validate the bet, start reel animation, then execute one backend play.
        if (TextUtils.isEmpty(String.valueOf(currentBet))) {
            showMessage("Enter bet");
            return;
        }

        double amount = currentBet;
        if (amount < minBet || amount > maxBet) {
            showMessage("Bet out of range");
            return;
        }

        if (isBlank(backendGameName)) {
            showMessage("Game not found");
            return;
        }

        double displayedBalanceBeforeSpin = currentBalance;
        if (displayedBalanceBeforeSpin >= amount) {
            currentBalance = Math.max(0.0, displayedBalanceBeforeSpin - amount);
            updateBalanceUI();
        }

        setControlsEnabled(false);
        showMessage("Spinning...");
        startSpinPreview();

        new Thread(() -> {
            // Balance is fetched before play to support net-win messaging and old responses.
            Double balanceBeforeSpin = playerService.getCurrentBalance();

            if (balanceBeforeSpin == null) {
                runOnUiThread(() -> {
                    currentBalance = displayedBalanceBeforeSpin;
                    updateBalanceUI();
                    handleSpinFailure("FAILED_TO_GET_BALANCE");
                });
                return;
            }

            if (balanceBeforeSpin < amount) {
                runOnUiThread(() -> {
                    stopSpinPreview();
                    currentBalance = balanceBeforeSpin;
                    updateBalanceUI();
                    showMessage("Insufficient funds");
                    setControlsEnabled(true);
                });
                return;
            }

            runOnUiThread(() -> {
                currentBalance = Math.max(0.0, balanceBeforeSpin - amount);
                updateBalanceUI();
            });

            Object response = playerService.playByGameName(backendGameName, amount);
            Double newBalance = extractBalanceOrNull(response);

            if (newBalance == null) {
                String message = responseToMessage(response);
                runOnUiThread(() -> {
                    stopSpinPreview();
                    currentBalance = balanceBeforeSpin;
                    updateBalanceUI();
                    showMessage(message);
                    setControlsEnabled(true);
                });
                return;
            }

            Double responsePayout = extractPayoutOrNull(response);
            double payout = responsePayout != null
                    ? responsePayout
                    : newBalance - (balanceBeforeSpin - amount);
            if (Math.abs(payout) < EPSILON) {
                payout = 0.0;
            }
            payout = Math.max(0.0, payout);

            double multiplier = amount > 0.0 ? payout / amount : 0.0;
            double finalPayout = payout;
            runOnUiThread(() -> handleSpinSuccess(amount, balanceBeforeSpin, newBalance, finalPayout, multiplier));
        }).start();
    }

    private void handleSpinSuccess(double amount,
                                   double balanceBeforeSpin,
                                   double newBalance,
                                   double payout,
                                   double multiplier) {
        // Stop the fake spin and reveal symbols chosen to match the backend multiplier.
        stopSpinPreview();
        currentBalance = newBalance;
        updateBalanceUI();

        setReelSymbols(symbolsForMultiplier(multiplier));
        setIllusionReelSymbols();
        animateResultReels();

        double netChange = newBalance - balanceBeforeSpin;
        String multiplierLabel = formatMultiplier(multiplier);

        if (isJackpotMultiplier(multiplier)) {
            showMessage(String.format(Locale.US, "JACKPOT %s | %.2f FUN", multiplierLabel, payout));
        } else if (payout <= 0.0) {
            showMessage("x0.0 | No win");
        } else if (netChange > 0.0) {
            showMessage(String.format(Locale.US, "WIN %s | +%.2f FUN", multiplierLabel, netChange));
        } else {
            showMessage(String.format(Locale.US, "PAYOUT %s | %.2f FUN", multiplierLabel, payout));
        }

        setControlsEnabled(true);
    }

    private void handleSpinFailure(String message) {
        // Restore controls after transport or backend validation failures.
        stopSpinPreview();
        showMessage(responseToMessage(message));
        setControlsEnabled(true);
    }

    private int[] symbolsForMultiplier(double multiplier) {
        // Deterministic symbol triples make the visual result explain the multiplier.
        if (isJackpotMultiplier(multiplier)) {
            return new int[]{
                    R.drawable.gem_2_purple,
                    R.drawable.gem_2_blue,
                    R.drawable.gem_2_purple
            };
        }

        if (closeTo(multiplier, 0.1)) {
            return new int[]{R.drawable.apple_red, R.drawable.apple_red, R.drawable.apple_green};
        }
        if (closeTo(multiplier, 0.5)) {
            return new int[]{R.drawable.apple_green, R.drawable.apple_green, R.drawable.apple_red};
        }
        if (closeTo(multiplier, 1.0)) {
            return new int[]{R.drawable.apple_green, R.drawable.apple_green, R.drawable.apple_green};
        }
        if (closeTo(multiplier, 1.1)) {
            return new int[]{R.drawable.apple_red, R.drawable.apple_red, R.drawable.apple_red};
        }
        if (closeTo(multiplier, 1.3)) {
            return new int[]{R.drawable.gem_1_green, R.drawable.gem_1_green, R.drawable.gem_1_green};
        }
        if (closeTo(multiplier, 1.5)) {
            return new int[]{R.drawable.gem_1_blue, R.drawable.gem_1_blue, R.drawable.gem_1_blue};
        }
        if (closeTo(multiplier, 2.0)) {
            return new int[]{R.drawable.gem_1_purple, R.drawable.gem_1_purple, R.drawable.gem_1_purple};
        }
        if (closeTo(multiplier, 2.5)) {
            return new int[]{R.drawable.gem_2_blue, R.drawable.gem_2_blue, R.drawable.gem_2_blue};
        }
        if (closeTo(multiplier, 3.5)) {
            return new int[]{R.drawable.gem_2_purple, R.drawable.gem_2_purple, R.drawable.gem_2_purple};
        }
        if (closeTo(multiplier, 6.5)) {
            return new int[]{R.drawable.gem_2_blue, R.drawable.gem_2_purple, R.drawable.gem_2_blue};
        }

        return randomMixedSymbols();
    }

    private int[] randomMixedSymbols() {
        // Used for fake spinning and for unknown multipliers.
        int first = random.nextInt(ALL_SYMBOLS.length);
        int second;
        int third;

        do {
            second = random.nextInt(ALL_SYMBOLS.length);
        } while (second == first);

        do {
            third = random.nextInt(ALL_SYMBOLS.length);
        } while (third == first || third == second);

        return new int[]{ALL_SYMBOLS[first], ALL_SYMBOLS[second], ALL_SYMBOLS[third]};
    }

    private void setReelSymbols(int[] symbols) {
        // Main row is the actual visible result row.
        if (symbols == null || symbols.length < 3) {
            symbols = randomMixedSymbols();
        }

        reelLeft.setImageResource(symbols[0]);
        reelCenter.setImageResource(symbols[1]);
        reelRight.setImageResource(symbols[2]);
    }

    private void setIllusionReelSymbols() {
        // Top and bottom rows keep movement visible around the main result row.
        int[] topSymbols = randomMixedSymbols();
        int[] bottomSymbols = randomMixedSymbols();

        reelTopLeft.setImageResource(topSymbols[0]);
        reelTopCenter.setImageResource(topSymbols[1]);
        reelTopRight.setImageResource(topSymbols[2]);
        reelBottomLeft.setImageResource(bottomSymbols[0]);
        reelBottomCenter.setImageResource(bottomSymbols[1]);
        reelBottomRight.setImageResource(bottomSymbols[2]);
    }

    private void startSpinPreview() {
        // Start both symbol cycling and reel transform animation.
        spinning = true;
        handler.removeCallbacks(spinTicker);
        handler.post(spinTicker);
        animateSpinReels();
    }

    private void stopSpinPreview() {
        // Stop scheduled symbol changes and restore all reel transforms.
        spinning = false;
        handler.removeCallbacks(spinTicker);
        resetReelTransforms();
    }

    private void animateSpinReels() {
        // Stagger all nine reel cells for a fuller slot-machine motion.
        animateSpinReel(reelTopLeft, 20L);
        animateSpinReel(reelTopCenter, 90L);
        animateSpinReel(reelTopRight, 160L);
        animateSpinReel(reelLeft, 0L);
        animateSpinReel(reelCenter, 70L);
        animateSpinReel(reelRight, 140L);
        animateSpinReel(reelBottomLeft, 40L);
        animateSpinReel(reelBottomCenter, 110L);
        animateSpinReel(reelBottomRight, 180L);
    }

    private void animateSpinReel(View reel, long delay) {
        // One cell flip used repeatedly by animateSpinReels().
        reel.animate().cancel();
        reel.setRotationX(0f);
        reel.animate()
                .rotationXBy(360f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setStartDelay(delay)
                .setDuration(460L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() ->
                        reel.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(120L)
                                .start()
                )
                .start();
    }

    private void animateResultReels() {
        // Pop only the winning/result row once backend data is known.
        animateResultReel(reelLeft, 0L);
        animateResultReel(reelCenter, 90L);
        animateResultReel(reelRight, 180L);
    }

    private void animateResultReel(View reel, long delay) {
        // Short reveal pulse for a final reel symbol.
        reel.animate().cancel();
        reel.setRotation(0f);
        reel.setRotationX(0f);
        reel.setRotationY(0f);
        reel.setScaleX(0.88f);
        reel.setScaleY(0.88f);
        reel.setAlpha(0.72f);
        reel.animate()
                .alpha(1f)
                .scaleX(1.08f)
                .scaleY(1.08f)
                .setStartDelay(delay)
                .setDuration(140L)
                .withEndAction(() ->
                        reel.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(110L)
                                .start()
                )
                .start();
    }

    private void resetReelTransforms() {
        // Normalize every ImageView so the next spin starts cleanly.
        resetReelTransform(reelTopLeft);
        resetReelTransform(reelTopCenter);
        resetReelTransform(reelTopRight);
        resetReelTransform(reelLeft);
        resetReelTransform(reelCenter);
        resetReelTransform(reelRight);
        resetReelTransform(reelBottomLeft);
        resetReelTransform(reelBottomCenter);
        resetReelTransform(reelBottomRight);
    }

    private void resetReelTransform(View reel) {
        // Cancel any pending property animation on a single reel cell.
        reel.animate().cancel();
        reel.setRotation(0f);
        reel.setRotationX(0f);
        reel.setRotationY(0f);
        reel.setScaleX(1f);
        reel.setScaleY(1f);
        reel.setAlpha(1f);
    }

    private void refreshBalanceFromBackend() {
        // Used when the Activity starts without a reliable balance value.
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
        // Prevent duplicate spins while a backend request is in progress.
        btnSlotSpin.setEnabled(enabled);
        btnSlotSpin.setAlpha(enabled ? 1f : 0.55f);
        btnSlotMinus.setEnabled(enabled);
        btnSlotPlus.setEnabled(enabled);
    }

    private void updateBalanceUI() {
        tvSlotBalance.setText(String.format(Locale.US, "%.2f FUN", currentBalance));
    }

    private void updateBetUI() {
        tvSlotBetAmount.setText(String.format(Locale.US, "%.2f", currentBet));
    }

    private void showMessage(String message) {
        tvSlotMessage.setText(message);
    }

    private void showWinningConditionsPopup() {
        // Build the paytable in code because each row combines text and drawable symbols.
        Dialog dialog = new Dialog(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(16));
        root.setBackgroundResource(R.drawable.card_bottom_bar_atlantis);

        TextView title = new TextView(this);
        title.setText("WINNING CONDITIONS");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        addConditionRow(list, "x0.0",
                new int[]{R.drawable.apple_red, R.drawable.apple_green, R.drawable.gem_1_blue},
                "Mixed symbols");
        addConditionRow(list, "x0.1",
                new int[]{R.drawable.apple_red, R.drawable.apple_red, R.drawable.apple_green},
                "Red red green");
        addConditionRow(list, "x0.5",
                new int[]{R.drawable.apple_green, R.drawable.apple_green, R.drawable.apple_red},
                "Green green red");
        addConditionRow(list, "x1.0",
                new int[]{R.drawable.apple_green, R.drawable.apple_green, R.drawable.apple_green},
                "Green apples");
        addConditionRow(list, "x1.1",
                new int[]{R.drawable.apple_red, R.drawable.apple_red, R.drawable.apple_red},
                "Red apples");
        addConditionRow(list, "x1.3",
                new int[]{R.drawable.gem_1_green, R.drawable.gem_1_green, R.drawable.gem_1_green},
                "Green gems");
        addConditionRow(list, "x1.5",
                new int[]{R.drawable.gem_1_blue, R.drawable.gem_1_blue, R.drawable.gem_1_blue},
                "Blue gems");
        addConditionRow(list, "x2.0",
                new int[]{R.drawable.gem_1_purple, R.drawable.gem_1_purple, R.drawable.gem_1_purple},
                "Purple gems");
        addConditionRow(list, "x2.5",
                new int[]{R.drawable.gem_2_blue, R.drawable.gem_2_blue, R.drawable.gem_2_blue},
                "Blue diamonds");
        addConditionRow(list, "x3.5",
                new int[]{R.drawable.gem_2_purple, R.drawable.gem_2_purple, R.drawable.gem_2_purple},
                "Purple diamonds");
        addConditionRow(list, "x6.5",
                new int[]{R.drawable.gem_2_blue, R.drawable.gem_2_purple, R.drawable.gem_2_blue},
                "Blue purple blue");
        addConditionRow(list, "JACKPOT",
                new int[]{R.drawable.gem_2_purple, R.drawable.gem_2_blue, R.drawable.gem_2_purple},
                "x10 / x20 / x40");

        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(430), getResources().getDisplayMetrics().heightPixels - dp(230))
        );
        scrollParams.topMargin = dp(12);
        root.addView(scrollView, scrollParams);

        TextView closeButton = new TextView(this);
        closeButton.setText("CLOSE");
        closeButton.setTextColor(Color.rgb(6, 34, 58));
        closeButton.setTextSize(16f);
        closeButton.setTypeface(Typeface.DEFAULT_BOLD);
        closeButton.setGravity(Gravity.CENTER);
        closeButton.setBackgroundResource(R.drawable.btn_bet_atlantis);
        closeButton.setOnClickListener(v -> dialog.dismiss());

        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
        );
        closeParams.topMargin = dp(12);
        root.addView(closeButton, closeParams);

        dialog.setContentView(root);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int maxWidth = getResources().getDisplayMetrics().widthPixels - dp(32);
            window.setLayout(Math.min(dp(390), maxWidth), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void addConditionRow(LinearLayout list, String multiplier, int[] symbols, String label) {
        // Adds one row to the paytable popup.
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(6), dp(6), dp(6), dp(6));

        TextView multiplierView = new TextView(this);
        multiplierView.setText(multiplier);
        multiplierView.setTextColor(Color.rgb(255, 235, 156));
        multiplierView.setTextSize(13f);
        multiplierView.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(multiplierView, new LinearLayout.LayoutParams(dp(78), dp(42)));

        LinearLayout symbolsView = new LinearLayout(this);
        symbolsView.setGravity(Gravity.CENTER_VERTICAL);
        symbolsView.setOrientation(LinearLayout.HORIZONTAL);
        for (int symbol : symbols) {
            ImageView imageView = new ImageView(this);
            imageView.setImageResource(symbol);
            imageView.setAdjustViewBounds(true);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(dp(30), dp(30));
            imageParams.setMargins(dp(1), 0, dp(1), 0);
            symbolsView.addView(imageView, imageParams);
        }
        row.addView(symbolsView, new LinearLayout.LayoutParams(dp(100), dp(42)));

        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextColor(Color.WHITE);
        labelView.setTextSize(12f);
        labelView.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(labelView, new LinearLayout.LayoutParams(
                0,
                dp(42),
                1f
        ));

        list.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
    }

    private String buildSubtitle() {
        // Compact provider/risk/bet-range label under the title.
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

    private double initialBet() {
        // Clamp the first bet to the game limits even if the JSON sent unusual values.
        double fallback = minBet > 0.0 ? minBet : 1.0;
        if (maxBet > 0.0) {
            return Math.min(Math.max(fallback, minBet), maxBet);
        }
        return fallback;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private Double extractBalanceOrNull(Object response) {
        // Support typed PlayResponse plus older Double/string response formats.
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
        // Typed responses expose payout directly, which is preferred when available.
        if (response instanceof PlayResponse) {
            PlayResponse playResponse = (PlayResponse) response;
            return playResponse.isSuccess() ? playResponse.getPayout() : null;
        }
        return null;
    }

    private boolean isJackpotMultiplier(double multiplier) {
        // Jackpot values are risk-dependent but historically map to these large multipliers.
        return closeTo(multiplier, 10.0)
                || closeTo(multiplier, 20.0)
                || closeTo(multiplier, 40.0)
                || (jackpotMultiplier > 0 && closeTo(multiplier, jackpotMultiplier));
    }

    private boolean closeTo(double actual, double expected) {
        return Math.abs(actual - expected) <= EPSILON;
    }

    private String formatMultiplier(double multiplier) {
        // Jackpot labels are cleaner without decimal places.
        if (isJackpotMultiplier(multiplier)) {
            return String.format(Locale.US, "x%.0f", multiplier);
        }

        return String.format(Locale.US, "x%.1f", multiplier);
    }

    private String responseToMessage(Object response) {
        // Convert backend status values into short player-facing text.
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
        if ("FAILED_TO_GET_BALANCE".equals(text)) {
            return "Balance unavailable";
        }
        if ("INSUFFICIENT_FUNDS".equals(text)) {
            return "Insufficient funds";
        }
        if ("BET_OUTSIDE_GAME_LIMITS".equals(text)) {
            return "Bet out of range";
        }
        if (text.length() > 48) {
            return text.substring(0, 48) + "...";
        }

        return text;
    }

    private void animateButtonPress(View button) {
        // Shared button press feedback for icon and text controls.
        button.animate().cancel();
        button.animate()
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(70L)
                .withEndAction(() ->
                        button.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(110L)
                                .start()
                )
                .start();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    public void finish() {
        // Return the updated balance so PlayerActivity can refresh its header.
        Intent data = new Intent();
        data.putExtra("updatedBalance", currentBalance);
        data.putExtra("ratedGameName", backendGameName);
        data.putExtra("newAverageRating", avgRating);
        setResult(RESULT_OK, data);
        super.finish();
    }

    @Override
    protected void onDestroy() {
        // Stop pending ticker callbacks if the Activity is closed mid-spin.
        stopSpinPreview();
        super.onDestroy();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
