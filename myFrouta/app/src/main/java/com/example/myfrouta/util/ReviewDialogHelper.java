package com.example.myfrouta.util;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.myfrouta.R;
import com.example.myfrouta.network.PlayerService;

import java.util.Locale;

/**
 * Shared review/rating dialog used by the game screens.
 *
 * This is exactly the dialog that used to live on the game card in PlayerActivity:
 * it inflates dialog_review_rating.xml, lets the user pick 1..5 stars, and submits
 * through the existing PlayerService.rateGameByName(...). Only its call site changed
 * (from the card to inside each game screen) - the rating data flow is untouched.
 */
public final class ReviewDialogHelper {

    private ReviewDialogHelper() {
    }

    /** Called on the UI thread with the new average once a rating is accepted by the backend. */
    public interface OnRated {
        void onRated(double newAverage);
    }

    public static void show(Activity activity,
                            PlayerService playerService,
                            String backendGameName,
                            String displayName,
                            OnRated onRated) {

        Dialog dialog = new Dialog(activity);
        View content = LayoutInflater.from(activity).inflate(R.layout.dialog_review_rating, null);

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

        tvReviewGameName.setText(displayName);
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
        btnSubmitReview.setOnClickListener(v -> submitReview(
                activity, playerService, dialog, backendGameName,
                selectedRating[0], btnSubmitReview, onRated));

        dialog.setContentView(content);
        dialog.show();

        // Pre-fill the stars with the player's previous rating (if any), fetched in the background
        // so the dialog opens instantly. If nothing was rated before, the stars stay at 0.
        new Thread(() -> {
            int previous = playerService.getPlayerRating(backendGameName);
            if (previous >= 1 && previous <= 5) {
                activity.runOnUiThread(() -> {
                    // Only apply if the user has not already tapped a star while it was loading.
                    if (selectedRating[0] == 0) {
                        selectedRating[0] = previous;
                        updateReviewStars(stars, previous);
                    }
                });
            }
        }).start();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int maxWidth = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 32);
            window.setLayout(Math.min(dp(activity, 340), maxWidth), LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void submitReview(Activity activity,
                                     PlayerService playerService,
                                     Dialog dialog,
                                     String backendGameName,
                                     int rating,
                                     View submitButton,
                                     OnRated onRated) {
        // Validate before disabling the button so users can correct the rating immediately.
        if (rating < 1 || rating > 5) {
            Toast.makeText(activity, "Select 1 to 5 stars first.", Toast.LENGTH_SHORT).show();
            return;
        }

        submitButton.setEnabled(false);
        submitButton.setAlpha(0.55f);

        new Thread(() -> {
            // Rating writes go through Master and return the new average score.
            Object response = playerService.rateGameByName(backendGameName, rating);

            activity.runOnUiThread(() -> {
                submitButton.setEnabled(true);
                submitButton.setAlpha(1f);

                if (response instanceof Double) {
                    double newAverage = (Double) response;
                    dialog.dismiss();
                    if (onRated != null) {
                        onRated.onRated(newAverage);
                    }
                    Toast.makeText(activity,
                            String.format(Locale.US, "Rating submitted: %.1f/5", newAverage),
                            Toast.LENGTH_SHORT).show();
                } else {
                    String message = response == null ? "Could not submit rating." : response.toString();
                    if ("ALREADY_RATED".equals(message)) {
                        message = "You have already reviewed this game.";
                    }
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private static void updateReviewStars(ImageButton[] stars, int rating) {
        // Highlight every star up to the selected rating.
        for (int index = 0; index < stars.length; index++) {
            boolean selected = index < rating;
            stars[index].setAlpha(selected ? 1f : 0.35f);
            stars[index].setScaleX(selected ? 1.04f : 0.94f);
            stars[index].setScaleY(selected ? 1.04f : 0.94f);
        }
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
