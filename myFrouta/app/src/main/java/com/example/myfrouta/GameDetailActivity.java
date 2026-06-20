package com.example.myfrouta;

import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

// Read-only details page for a selected backend Game.
public class GameDetailActivity extends AppCompatActivity {
    private TextView tvDetailTitle;
    private TextView tvDetailProvider;
    private TextView tvDetailThemeLabel;
    private TextView tvDetailStory;
    private TextView tvDetailStats;
    private ImageView ivDetailBanner;
    private TextView tvInfoRisk;
    private TextView tvInfoCategory;
    private TextView tvInfoLimits;
    private TextView tvInfoJackpot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game_detail);

        bindViews();

        // Let the system action bar act as a simple back control when it exists.
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        // PlayerActivity sends all game metadata through Intent extras to avoid another network call.
        String gameName = getIntent().getStringExtra("gameName");
        String displayGameName = getIntent().getStringExtra("displayGameName");


        String providerName = getIntent().getStringExtra("providerName");
        double stars = getIntent().getDoubleExtra("stars", 0.0);
        String riskLevel = getIntent().getStringExtra("riskLevel");
        String betCategory = getIntent().getStringExtra("betCategory");
        double minBet = getIntent().getDoubleExtra("minBet", 0.0);
        double maxBet = getIntent().getDoubleExtra("maxBet", 0.0);
        int jackpot = getIntent().getIntExtra("jackpot", 0);
        int themeIndex = getIntent().getIntExtra("themeIndex", 0);

        tvDetailTitle.setText(displayGameName);
        tvDetailProvider.setText(providerName);
        tvDetailStats.setText(String.format(
                Locale.US,
                "Stars %.1f - %s - %s",
                stars,
                riskLevel == null ? "" : riskLevel.toUpperCase(Locale.US),
                betCategory == null ? "" : betCategory
        ));

        tvInfoRisk.setText(riskLevel == null ? "-" : riskLevel);
        tvInfoCategory.setText(betCategory == null ? "-" : betCategory);
        tvInfoLimits.setText(String.format(Locale.US, "%.2f - %.2f FUN", minBet, maxBet));
        tvInfoJackpot.setText("x" + jackpot);

        // The theme index only controls local artwork/copy for this informational screen.
        applyTheme(themeIndex);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(displayGameName);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void bindViews() {
        // Keep all findViewById calls together so layout changes are easy to audit.
        tvDetailTitle = findViewById(R.id.tvDetailTitle);
        tvDetailProvider = findViewById(R.id.tvDetailProvider);
        tvDetailThemeLabel = findViewById(R.id.tvDetailThemeLabel);
        tvDetailStory = findViewById(R.id.tvDetailStory);
        tvDetailStats = findViewById(R.id.tvDetailStats);
        ivDetailBanner = findViewById(R.id.ivDetailBanner);
        tvInfoRisk = findViewById(R.id.tvInfoRisk);
        tvInfoCategory = findViewById(R.id.tvInfoCategory);
        tvInfoLimits = findViewById(R.id.tvInfoLimits);
        tvInfoJackpot = findViewById(R.id.tvInfoJackpot);
    }

    private void applyTheme(int themeIndex) {

        // Cycle through the available generic detail themes.
        int normalized = themeIndex % 3;

        if (normalized == 0) {
            ivDetailBanner.setImageResource(R.drawable.banner_gold);
            tvDetailThemeLabel.setText("Golden Fortune");
            tvDetailStory.setText("A warm premium vibe with rich highlights and a classic jackpot atmosphere. Perfect for high-energy spins that feel luxurious and bold.");
        } else if (normalized == 1) {
            ivDetailBanner.setImageResource(R.drawable.banner_neon);
            tvDetailThemeLabel.setText("Neon Rush");
            tvDetailStory.setText("Fast, electric and futuristic. This screen is built to feel like a late-night arcade casino with bright contrast and a sharp modern edge.");
        } else {
            ivDetailBanner.setImageResource(R.drawable.banner_royal);
            tvDetailThemeLabel.setText("Royal Vault");
            tvDetailStory.setText("A darker and more mysterious style with a prestige feel. It is meant to feel exclusive, strategic and slightly dramatic.");
        }
    }
}
