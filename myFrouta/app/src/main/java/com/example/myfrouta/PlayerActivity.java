package com.example.myfrouta;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.Spinner;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.PlayerService;
import com.example.myfrouta.util.Constants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import frout.Game;

// Main player dashboard: shows balance, filters/searches games, opens game screens, and handles ratings.
public class PlayerActivity extends AppCompatActivity {

    // Some older backend responses include balance inside text, so this extracts it when needed.
    private static final Pattern BALANCE_PATTERN =
            Pattern.compile("New Balance\\s*=\\s*([0-9]+(?:\\.[0-9]+)?)");

    private TextView tvPlayerName, tvPlayerBalance, tvEmptyState, tvStatus;

    private EditText etFilterProvider, etFilterStars;

    private View btnAddBalanceTop, btnApplyFilters, btnCloseFilters;
    private ImageButton btnOpenFilters;

    private LinearLayout llGamesContainer;
    private View filterOverlay, filterPanel;

    // Filter controls are arrow-driven instead of Spinner widgets.
    private TextView tvRiskValue, tvCategoryValue;
    private View btnNextRisk, btnPrevRisk, btnNextCategory, btnPrevCategory;
    private ImageView ivRiskLow, ivRiskMedium, ivRiskHigh;
    private ImageView ivCategoryLow, ivCategoryMid, ivCategoryHigh;
    private ImageButton[] filterStars;
    private int minStarsFilter = 0;

    private String[] risks = {"Any", "low", "medium", "high"};
    private int riskIndex = 0;

    private String[] categories = {"Any", "$", "$$", "$$$"};
    private int categoryIndex = 0;

    private String currentPlayerId, currentUsername;

    private PlayerService playerService;
    // Current cards rendered on screen.
    private final List<Game> gameList = new ArrayList<>();
    private final Set<String> favoriteGameNames = new HashSet<>();

    private double currentBalance = 0.0;

    private ActivityResultLauncher<Intent> slotGameLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        bindViews();
        setupLaunchers();
        setupArrows();

        if (getSupportActionBar() != null) getSupportActionBar().hide();

        currentPlayerId = getIntent().getStringExtra("PLAYER_ID");
        currentUsername = getIntent().getStringExtra("USERNAME");

        // Fall back to a default id so the screen remains usable during local testing.
        if (currentPlayerId == null || currentPlayerId.trim().isEmpty())
            currentPlayerId = Constants.DEFAULT_PLAYER_ID;

        if (currentUsername == null || currentUsername.trim().isEmpty())
            currentUsername = currentPlayerId;

        playerService = new PlayerService(
                currentPlayerId,
                Constants.MASTER_HOST,
                Constants.MASTER_PORT
        );

        tvPlayerName.setText(currentUsername);

        // Balance and games are loaded asynchronously because they require TCP requests to the Master.
        tvPlayerBalance.setText("Loading...");

        btnAddBalanceTop.setOnClickListener(v -> showAddBalanceDialog());
        btnOpenFilters.setOnClickListener(v -> showFilterOverlay());
        btnCloseFilters.setOnClickListener(v -> hideFilterOverlay());
        filterOverlay.setOnClickListener(v -> hideFilterOverlay());
        filterPanel.setOnClickListener(v -> { });
        btnCloseFilters.bringToFront();
        btnApplyFilters.setOnClickListener(v -> performSearchFromOverlay());

        loadInitialDashboardData();
    }

    private void bindViews() {
        // Keep view binding in one method so layout id changes are localized.
        tvPlayerName = findViewById(R.id.tvPlayerName);
        tvPlayerBalance = findViewById(R.id.tvPlayerBalance);
        btnAddBalanceTop = findViewById(R.id.btnAddBalanceTop);

        llGamesContainer = findViewById(R.id.llGamesContainer);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        tvStatus = findViewById(R.id.tvStatus);

        btnOpenFilters = findViewById(R.id.btnOpenFilters);

        filterOverlay = findViewById(R.id.filterOverlay);
        filterPanel = findViewById(R.id.filterPanel);
        etFilterProvider = findViewById(R.id.etFilterProvider);
        etFilterStars = findViewById(R.id.etFilterStars);

        //  arrows
        tvRiskValue = findViewById(R.id.tvRiskValue);
        tvCategoryValue = findViewById(R.id.tvCategoryValue);
        btnNextRisk = findViewById(R.id.btnNextRisk);
        btnPrevRisk = findViewById(R.id.btnPrevRisk);
        btnNextCategory = findViewById(R.id.btnNextCategory);
        btnPrevCategory = findViewById(R.id.btnPrevCategory);

        btnApplyFilters = findViewById(R.id.btnApplyFilters);
        btnCloseFilters = findViewById(R.id.btnCloseFilters);

        ivRiskLow = findViewById(R.id.ivRiskLow);
        ivRiskMedium = findViewById(R.id.ivRiskMedium);
        ivRiskHigh = findViewById(R.id.ivRiskHigh);
        ivCategoryLow = findViewById(R.id.ivCategoryLow);
        ivCategoryMid = findViewById(R.id.ivCategoryMid);
        ivCategoryHigh = findViewById(R.id.ivCategoryHigh);
        filterStars = new ImageButton[] {
                findViewById(R.id.btnFilterStar1),
                findViewById(R.id.btnFilterStar2),
                findViewById(R.id.btnFilterStar3),
                findViewById(R.id.btnFilterStar4),
                findViewById(R.id.btnFilterStar5)
        };
    }

    private void setupArrows() {
        // Initialize filter labels and connect arrow buttons to cycle through allowed values.
        tvRiskValue.setText(risks[riskIndex]);
        tvCategoryValue.setText(categories[categoryIndex]);
        setupFilterStars();
        updateRiskFilterImages();
        updateCategoryFilterImages();

        btnNextRisk.setOnClickListener(v -> {
            riskIndex = (riskIndex + 1) % risks.length;
            tvRiskValue.setText(risks[riskIndex]);
            updateRiskFilterImages();
        });

        btnPrevRisk.setOnClickListener(v -> {
            riskIndex = (riskIndex - 1 + risks.length) % risks.length;
            tvRiskValue.setText(risks[riskIndex]);
            updateRiskFilterImages();
        });

        btnNextCategory.setOnClickListener(v -> {
            categoryIndex = (categoryIndex + 1) % categories.length;
            tvCategoryValue.setText(categories[categoryIndex]);
            updateCategoryFilterImages();
        });

        btnPrevCategory.setOnClickListener(v -> {
            categoryIndex = (categoryIndex - 1 + categories.length) % categories.length;
            tvCategoryValue.setText(categories[categoryIndex]);
            updateCategoryFilterImages();
        });
    }

    private void setupFilterStars() {
        // Star buttons store the minimum rating filter as an integer from 1 to 5.
        for (int index = 0; index < filterStars.length; index++) {
            final int selectedStars = index + 1;
            filterStars[index].setOnClickListener(v -> {
                minStarsFilter = selectedStars;
                etFilterStars.setText(String.valueOf(minStarsFilter));
                updateFilterStars();
            });
        }

        updateFilterStars();
    }

    private void updateFilterStars() {
        // Selected stars are brighter and slightly larger than inactive stars.
        for (int index = 0; index < filterStars.length; index++) {
            boolean selected = index < minStarsFilter;
            filterStars[index].setAlpha(selected ? 1.0f : 0.32f);
            filterStars[index].setScaleX(selected ? 1.05f : 0.92f);
            filterStars[index].setScaleY(selected ? 1.05f : 0.92f);
        }
    }

    private void updateRiskFilterImages() {
        updateThreeImageFilter(riskIndex, ivRiskLow, ivRiskMedium, ivRiskHigh);
    }

    private void updateCategoryFilterImages() {
        updateThreeImageFilter(categoryIndex, ivCategoryLow, ivCategoryMid, ivCategoryHigh);
    }

    private void updateThreeImageFilter(int selectedIndex,
                                        ImageView first,
                                        ImageView second,
                                        ImageView third) {
        // Index 0 means "Any", so all three images stay visible.
        ImageView[] images = {first, second, third};
        boolean showAll = selectedIndex == 0;

        for (int index = 0; index < images.length; index++) {
            ImageView image = images[index];
            boolean visible = showAll || selectedIndex == index + 1;
            image.setVisibility(visible ? View.VISIBLE : View.GONE);
            image.setAlpha(showAll ? 0.88f : 1.0f);
            image.setScaleX(showAll ? 0.96f : 1.08f);
            image.setScaleY(showAll ? 0.96f : 1.08f);
        }
    }

    private void setupLaunchers() {
        // Game Activities return an updated balance so this dashboard stays in sync after a play.
        slotGameLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getData() != null && result.getData().hasExtra("updatedBalance")) {
                        currentBalance = result.getData().getDoubleExtra("updatedBalance", currentBalance);
                        updateBalanceUI();
                    }
                }
        );
    }

    private void loadInitialDashboardData() {
        setBusy(true, "Loading games...");

        new Thread(() -> {
            Double balance = playerService.getCurrentBalance();
            Set<String> favorites = playerService.getFavoriteGameNames();
            List<Game> results = playerService.search(null, null, null, null);

            runOnUiThread(() -> {
                if (balance != null) {
                    currentBalance = balance;
                    updateBalanceUI();
                }

                favoriteGameNames.clear();
                favoriteGameNames.addAll(favorites);

                gameList.clear();
                gameList.addAll(results);
                renderGames();

                tvStatus.setText(results.isEmpty()
                        ? "No games available."
                        : "Showing " + results.size() + " game(s).");

                setBusy(false, null);
            });
        }).start();
    }

    private void performSearchFromOverlay() {
        // Read filter form values once, then pass normalized values to PlayerService.
        String provider = etFilterProvider.getText().toString().trim();

        String starsText = etFilterStars.getText().toString().trim();
        Double minStars = null;
        if (!TextUtils.isEmpty(starsText)) {
            try {
                minStars = Double.parseDouble(starsText);
            } catch (NumberFormatException e) {
                showToast("Invalid stars.");
                return;
            }
        }

        String risk = risks[riskIndex];
        if ("Any".equalsIgnoreCase(risk)) risk = null;

        String category = categories[categoryIndex];
        if ("Any".equalsIgnoreCase(category)) category = null;

        setBusy(true, "Filtering games...");


        Double finalMinStars = minStars;
        String finalRisk = risk;
        String finalCategory = category;
        new Thread(() -> {
            List<Game> results = playerService.search(provider, finalMinStars, finalRisk, finalCategory);

            runOnUiThread(() -> {
                gameList.clear();
                gameList.addAll(results);
                renderGames();

                tvStatus.setText(results.isEmpty()
                        ? "No games matched your filters."
                        : "Found " + results.size() + " game(s).");

                clearFilterFields();
                hideFilterOverlay();
                setBusy(false, null);
            });
        }).start();
    }

    private void clearFilterFields() {
        // Reset the overlay back to the broadest search after each submitted filter.
        etFilterProvider.setText("");
        etFilterStars.setText("");

        riskIndex = 0;
        categoryIndex = 0;
        minStarsFilter = 0;

        tvRiskValue.setText(risks[riskIndex]);
        tvCategoryValue.setText(categories[categoryIndex]);
        updateRiskFilterImages();
        updateCategoryFilterImages();
        updateFilterStars();
    }

    private void showAddBalanceDialog() {
        // Custom dialog keeps balance top-up inside the player flow.
        Dialog dialog = new Dialog(this);
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_add_balance, null);

        EditText etAmount = content.findViewById(R.id.etAddBalanceAmount);
        ImageButton btnQuick5 = content.findViewById(R.id.btnQuick5);
        ImageButton btnQuick10 = content.findViewById(R.id.btnQuick10);
        ImageButton btnQuick20 = content.findViewById(R.id.btnQuick20);
        ImageButton btnCancel = content.findViewById(R.id.btnCancelAddBalance);
        ImageButton btnConfirm = content.findViewById(R.id.btnConfirmAddBalance);

        btnQuick5.setOnClickListener(v -> setDialogAmount(etAmount, 5.0));
        btnQuick10.setOnClickListener(v -> setDialogAmount(etAmount, 10.0));
        btnQuick20.setOnClickListener(v -> setDialogAmount(etAmount, 20.0));

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnConfirm.setOnClickListener(v -> {
            // Validate the text field before sending AddBalanceRequest.
            String amountText = etAmount.getText().toString().trim();

            if (TextUtils.isEmpty(amountText)) {
                showToast("Enter tokens first.");
                return;
            }

            double tokens;
            try {
                tokens = Double.parseDouble(amountText);
            } catch (Exception e) {
                showToast("Invalid amount.");
                return;
            }

            dialog.dismiss();
            performAddBalance(tokens);
        });

        dialog.setContentView(content);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int maxWidth = getResources().getDisplayMetrics().widthPixels - dp(32);
            window.setLayout(Math.min(dp(360), maxWidth), LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    private void setDialogAmount(EditText target, double amount) {
        target.setText(String.format(Locale.US, "%.0f", amount));
        target.setSelection(target.getText().length());
    }

    private void performAddBalance(double tokens) {
        // Reject invalid top-ups locally; only valid token amounts reach the backend.
        if (tokens <= 0.0) {
            showToast("Tokens must be positive.");
            return;
        }

        setBusy(true, "Adding balance...");

        // Backend returns the new balance as a Double, or an error string.
        new Thread(() -> {
            Object response = playerService.addBalance(tokens);

            runOnUiThread(() -> {
                extractAndApplyBalanceIfPresent(response);
                setBusy(false, null);
            });
        }).start();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void loadCurrentBalanceFromBackend() {
        // Balance can change on the backend, so the dashboard refreshes it when opened.
        new Thread(() -> {
            Double balance = playerService.getCurrentBalance();

            runOnUiThread(() -> {
                if (balance != null) {
                    currentBalance = balance;
                    updateBalanceUI();
                }
            });
        }).start();
    }

    private void updateBalanceUI() {
        tvPlayerBalance.setText(String.format(Locale.US, "%.2f FUN", currentBalance));
    }

    private void renderGames() {
        // Rebuild the card list from the current gameList snapshot.
        llGamesContainer.removeAllViews();

        if (gameList.isEmpty()) {
            tvEmptyState.setVisibility(View.VISIBLE);
            return;
        }

        tvEmptyState.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        List<Game> gamesToRender = sortFavoritesFirst(gameList);

        for (int i = 0; i < gamesToRender.size(); i++) {
            // Each card is populated from the serializable Game object returned by search.
            final Game game = gamesToRender.get(i);
            View card = inflater.inflate(R.layout.item_game, llGamesContainer, false);

            TextView tvGameName = card.findViewById(R.id.tvGameName);
            TextView tvProviderName = card.findViewById(R.id.tvProviderName);
            TextView tvAverageRating = card.findViewById(R.id.tvAverageRating);
            TextView tvGameMeta = card.findViewById(R.id.tvGameMeta);
            TextView tvCardHint = card.findViewById(R.id.tvCardHint);
            ImageView ivGameBanner = card.findViewById(R.id.ivGameBanner);

            tvGameName.setText(displayNameFor(game));
            tvProviderName.setText(game.getProviderName());
            tvAverageRating.setText(String.format(Locale.US,
                    "Average rating: %.1f/5",
                    game.getStars()));
            tvGameMeta.setText(String.format(Locale.US,
                    "Risk: %s\nBet: %s",
                    game.getRiskLevel(),
                    game.getBetCategory()));
            tvCardHint.setText(String.format(Locale.US,
                    "Min %.2f  Max %.2f  Jackpot x%d",
                    game.getMinbet(),
                    game.getMaxbet(),
                    game.getJackpot()));

            if (!applyBackendLogo(ivGameBanner, game)) {
                applyFallbackBanner(ivGameBanner, i);
            }

            ImageButton btnReview = card.findViewById(R.id.btnCardRate);
            ImageButton btnFavorite = card.findViewById(R.id.btnFavorite);
            // Card tap opens the game. Review and favorite have their own button handlers.

            int finalI = i;

            card.setOnClickListener(v -> {
                Intent intent = buildGameIntent(game, finalI);
                slotGameLauncher.launch(intent);
            });

            // Rating opens a local dialog first, then submits the selected value to the backend.
            btnReview.setOnClickListener(v -> showReviewDialog(game));
            bindFavoriteButton(btnFavorite, game);



            llGamesContainer.addView(card);
        }
    }

    private List<Game> sortFavoritesFirst(List<Game> games) {
        List<Game> sortedGames = new ArrayList<>(games);

        Collections.sort(sortedGames, (left, right) -> {
            boolean leftFavorite = isFavoriteGame(left);
            boolean rightFavorite = isFavoriteGame(right);

            if (leftFavorite == rightFavorite) {
                return 0;
            }

            return leftFavorite ? -1 : 1;
        });

        return sortedGames;
    }

    private boolean isFavoriteGame(Game game) {
        return game != null && favoriteGameNames.contains(game.getGameName());
    }

    private void bindFavoriteButton(ImageButton btnFavorite, Game game) {
        if (btnFavorite == null) {
            return;
        }

        boolean isFavorite = isFavoriteGame(game);
        btnFavorite.setImageResource(isFavorite
                ? R.drawable.ic_favorite_filled
                : R.drawable.ic_favorite_empty);
        btnFavorite.setSelected(isFavorite);

        btnFavorite.setOnClickListener(v -> {
            boolean newFavoriteState = !favoriteGameNames.contains(game.getGameName());
            btnFavorite.setEnabled(false);
            btnFavorite.setAlpha(0.55f);

            new Thread(() -> {
                Object response = playerService.setFavorite(game.getGameName(), newFavoriteState);

                runOnUiThread(() -> {
                    btnFavorite.setEnabled(true);
                    btnFavorite.setAlpha(1f);

                    if (isFavoriteUpdateSuccess(response, newFavoriteState)) {
                        if (newFavoriteState) {
                            favoriteGameNames.add(game.getGameName());
                        } else {
                            favoriteGameNames.remove(game.getGameName());
                        }

                        renderGames();
                        tvStatus.setText(newFavoriteState
                                ? "Added to favorites."
                                : "Removed from favorites.");
                    } else {
                        String message = response == null
                                ? "Could not update favorite."
                                : response.toString();
                        showToast(message);
                        tvStatus.setText(message);
                    }
                });
            }).start();
        });
    }

    private boolean isFavoriteUpdateSuccess(Object response, boolean desiredFavoriteState) {
        String expectedResponse = desiredFavoriteState ? "FAVORITE_ADDED" : "FAVORITE_REMOVED";
        return expectedResponse.equals(response);
    }

    private boolean applyBackendLogo(ImageView imageView, Game game) {
        // GameLogo is expected to be Base64 from the backend JsonLoader.
        if (game == null || game.getGameLogo() == null || game.getGameLogo().trim().isEmpty()) {
            return false;
        }

        try {
            byte[] decodedLogo = Base64.decode(game.getGameLogo(), Base64.DEFAULT);
            Bitmap bitmap = BitmapFactory.decodeByteArray(decodedLogo, 0, decodedLogo.length);
            if (bitmap == null) {
                return false;
            }

            imageView.setBackgroundColor(Color.TRANSPARENT);
            imageView.setImageBitmap(bitmap);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void applyFallbackBanner(ImageView imageView, int position) {
        // Use generic local banners when a backend logo is missing or invalid.
        imageView.setImageDrawable(null);

        int theme = position % 3;
        if (theme == 0) {
            imageView.setBackgroundResource(R.drawable.banner_gold);
        } else if (theme == 1) {
            imageView.setBackgroundResource(R.drawable.banner_neon);
        } else {
            imageView.setBackgroundResource(R.drawable.banner_royal);
        }
    }

    private void showReviewDialog(Game game) {
        // The dialog gathers a star value locally, then submitReview sends it to the backend.
        Dialog dialog = new Dialog(this);
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_review_rating, null);

        TextView tvReviewGameName = content.findViewById(R.id.tvReviewGameName);
        ImageButton btnCancelReview = content.findViewById(R.id.btnCancelReview);
        View btnSubmitReview = content.findViewById(R.id.btnSubmitReview);
        ImageButton[] stars = {
                content.findViewById(R.id.btnReviewStar1),
                content.findViewById(R.id.btnReviewStar2),
                content.findViewById(R.id.btnReviewStar3),
                content.findViewById(R.id.btnReviewStar4),
                content.findViewById(R.id.btnReviewStar5)
        };

        tvReviewGameName.setText(displayNameFor(game));
        updateReviewStars(stars, 0);
        final int[] selectedRating = {0};

        for (int index = 0; index < stars.length; index++) {
            final int rating = index + 1;
            stars[index].setOnClickListener(v -> {
                selectedRating[0] = rating;
                updateReviewStars(stars, rating);
                v.animate().cancel();
                v.animate().scaleX(1.16f).scaleY(1.16f).setDuration(80)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(110).start())
                        .start();
            });
        }

        btnCancelReview.setOnClickListener(v -> dialog.dismiss());
        btnSubmitReview.setOnClickListener(v ->
                submitReview(dialog, game, selectedRating[0], btnSubmitReview));

        dialog.setContentView(content);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int maxWidth = getResources().getDisplayMetrics().widthPixels - dp(32);
            window.setLayout(Math.min(dp(340), maxWidth), LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    private void submitReview(Dialog dialog,
                              Game game,
                              int rating,
                              View submitButton) {
        // Validate before disabling the button so users can correct the rating immediately.
        if (rating < 1 || rating > 5) {
            showToast("Select 1 to 5 stars first.");
            return;
        }

        submitButton.setEnabled(false);
        submitButton.setAlpha(0.55f);

        new Thread(() -> {
            // Rating writes go through Master and return the new average score.
            Object response = playerService.rateGameByName(game.getGameName(), rating);

            runOnUiThread(() -> {
                submitButton.setEnabled(true);
                submitButton.setAlpha(1f);

                if (response instanceof Double) {
                    double newAverage = (Double) response;
                    game.setStars(newAverage);
                    game.setNoOfVotes(game.getNoOfVotes() + 1);
                    renderGames();
                    dialog.dismiss();
                    showToast(String.format(Locale.US, "Rating submitted: %.1f/5", newAverage));
                } else {
                    String message = response == null ? "Could not submit rating." : response.toString();
                    showToast(message);
                }
            });
        }).start();
    }

    private void updateReviewStars(ImageButton[] stars, int rating) {
        // Highlight every star up to the selected rating.
        for (int index = 0; index < stars.length; index++) {
            boolean selected = index < rating;
            stars[index].setAlpha(selected ? 1f : 0.35f);
            stars[index].setScaleX(selected ? 1.04f : 0.94f);
            stars[index].setScaleY(selected ? 1.04f : 0.94f);
        }
    }

    private void showFilterOverlay() {
        filterOverlay.setVisibility(View.VISIBLE);
    }

    private Intent buildGameIntent(Game game, int themeFallback) {
        // Route by game name/provider/hash signals while keeping one shared Game card UI.
        Class<?> targetActivity;

        if (isMinesGame(game)) {
            targetActivity = MinesGameActivity.class;
        } else if (isDiceGame(game)) {
            targetActivity = DiceGameActivity.class;
        } else if (isWheelGame(game)) {
            targetActivity = WheelGameActivity.class;
        } else if (isPlinkoGame(game)) {
            targetActivity = PlinkoGameActivity.class;
        } else {
            targetActivity = SlotGameActivity.class;
        }

        Intent intent = new Intent(PlayerActivity.this, targetActivity);
        // Pass all metadata the game screen needs so it does not have to search again.
        intent.putExtra("gameName", game.getGameName());
        intent.putExtra("displayGameName", displayNameFor(game));
        intent.putExtra("backendGameName", game.getGameName());
        intent.putExtra("providerName", game.getProviderName());
        intent.putExtra("riskLevel", game.getRiskLevel());
        intent.putExtra("betCategory", game.getBetCategory());
        intent.putExtra("minBet", game.getMinbet());
        intent.putExtra("maxBet", game.getMaxbet());
        intent.putExtra("jackpot", game.getJackpot());
        intent.putExtra("multipliers", game.getMultipliers());
        intent.putExtra("themeIndex", themeIndexFor(game, themeFallback % 3));
        intent.putExtra("currentBalance", currentBalance);
        intent.putExtra("PLAYER_ID", currentPlayerId);
        return intent;
    }

    private boolean isDiceGame(Game game) {
        // Dice games may be named differently, so check several backend fields.
        return containsDiceSignal(game.getGameName())
                || containsDiceSignal(displayNameFor(game))
                || containsDiceSignal(game.getProviderName())
                || containsDiceSignal(game.getBetCategory())
                || containsDiceSignal(game.getHashKey());
    }

    private boolean containsDiceSignal(String value) {
        // Normalize to lowercase to make routing independent of manager-entered capitalization.
        if (value == null) {
            return false;
        }

        String normalized = value.toLowerCase(Locale.US);
        return normalized.contains("dice")
                || normalized.contains("high-low")
                || normalized.contains("high low")
                || normalized.contains("hi-lo")
                || normalized.contains("hilo");
    }

    private boolean isMinesGame(Game game) {
        // Mines has a dedicated Activity because it reveals multiple boxes in one response.
        return containsMinesSignal(game.getGameName())
                || containsMinesSignal(displayNameFor(game))
                || containsMinesSignal(game.getProviderName())
                || containsMinesSignal(game.getHashKey());
    }

    private boolean containsMinesSignal(String value) {
        if (value == null) {
            return false;
        }

        return value.toLowerCase(Locale.US).contains("mines");
    }

    private boolean isWheelGame(Game game) {
        // Wheel-like games share the WheelGameActivity visualization.
        return containsWheelSignal(game.getGameName())
                || containsWheelSignal(displayNameFor(game))
                || containsWheelSignal(game.getBetCategory());
    }

    private boolean isPlinkoGame(Game game) {
        // Plinko is a one-shot game but needs its own custom board animation.
        return containsPlinkoSignal(game.getGameName())
                || containsPlinkoSignal(displayNameFor(game))
                || containsPlinkoSignal(game.getProviderName())
                || containsPlinkoSignal(game.getHashKey());
    }

    private String displayNameFor(Game game) {
        // FruitSlotTheme can rename backend slot games for a friendlier title.
        if (FruitSlotTheme.isFruitSlotGame(game)) {
            return FruitSlotTheme.DISPLAY_GAME_NAME;
        }
        return game.getGameName();
    }

    private int themeIndexFor(Game game, int fallback) {
        return FruitSlotTheme.themeIndexFor(game, fallback);
    }

    private boolean containsWheelSignal(String value) {
        if (value == null) {
            return false;
        }

        String normalized = value.toLowerCase(Locale.US);

        return normalized.contains("wheel")
                || normalized.contains("roulette")
                || normalized.contains("wheel of fortune")
                || normalized.contains("lucky wheel");
    }

    private boolean containsPlinkoSignal(String value) {
        if (value == null) {
            return false;
        }

        return value.toLowerCase(Locale.US).contains("plinko");
    }

    private void hideFilterOverlay() {
        hideKeyboard();
        filterOverlay.setVisibility(View.GONE);
    }

    private void hideKeyboard() {
        View focusedView = getCurrentFocus();
        View keyboardTokenView = focusedView != null ? focusedView : filterOverlay;
        InputMethodManager inputManager =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);

        if (inputManager != null && keyboardTokenView != null) {
            inputManager.hideSoftInputFromWindow(keyboardTokenView.getWindowToken(), 0);
        }

        if (focusedView != null) {
            focusedView.clearFocus();
        }
    }

    private void setBusy(boolean busy, String message) {
        // Disable global controls while a network operation is in flight.
        btnAddBalanceTop.setEnabled(!busy);
        btnApplyFilters.setEnabled(!busy);
        btnOpenFilters.setEnabled(!busy);

        if (busy && message != null) tvStatus.setText(message);
    }

    private void extractAndApplyBalanceIfPresent(Object response) {
        // Newer responses may be Double; older text responses can still contain "New Balance = ...".
        if (response instanceof Double) {
            currentBalance = (Double) response;
            updateBalanceUI();
            return;
        }

        if (response != null) {
            Matcher matcher = BALANCE_PATTERN.matcher(response.toString());
            if (matcher.find()) {
                currentBalance = Double.parseDouble(matcher.group(1));
                updateBalanceUI();
            }
        }
    }

    private void showToast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
