package com.example.myfrouta.manager.ui;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.example.myfrouta.manager.R;

import frout.Game;

/**
 * Form to create a new Game and send it to the Master.
 *
 * Unlike the console Manager (which reads a JSON file path), the manager app builds the
 * Game object directly from form fields — no file paths on Android.
 */
public class AddGameActivity extends BaseManagerActivity {

    private EditText etName;
    private EditText etProvider;
    private EditText etStars;
    private EditText etVotes;
    private EditText etMinBet;
    private EditText etMaxBet;
    private EditText etRisk;
    private EditText etLogo;
    private EditText etHashKey;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_game);

        etName = findViewById(R.id.etAddName);
        etProvider = findViewById(R.id.etAddProvider);
        etStars = findViewById(R.id.etAddStars);
        etVotes = findViewById(R.id.etAddVotes);
        etMinBet = findViewById(R.id.etAddMinBet);
        etMaxBet = findViewById(R.id.etAddMaxBet);
        etRisk = findViewById(R.id.etAddRisk);
        etLogo = findViewById(R.id.etAddLogo);
        etHashKey = findViewById(R.id.etAddHashKey);
        tvResult = findViewById(R.id.tvAddResult);

        Button btnAdd = findViewById(R.id.btnSubmitGame);
        btnAdd.setOnClickListener(v -> onSubmit());
    }

    private void onSubmit() {
        String name = text(etName);
        String provider = text(etProvider);
        String risk = text(etRisk).toLowerCase();
        String logo = text(etLogo);
        String hashKey = text(etHashKey);

        if (name.isEmpty() || provider.isEmpty()) {
            showResult("Game name and provider are required.");
            return;
        }
        if (!risk.equals("low") && !risk.equals("medium") && !risk.equals("high")) {
            showResult("Risk must be low / medium / high.");
            return;
        }

        Double stars = parseDouble(etStars);
        Integer votes = parseInt(etVotes);
        Double minBet = parseDouble(etMinBet);
        Double maxBet = parseDouble(etMaxBet);

        if (stars == null || votes == null || minBet == null || maxBet == null) {
            showResult("Stars, votes, min bet and max bet must be valid numbers.");
            return;
        }
        if (minBet < 0.1) {
            showResult("MinBet must be >= 0.1.");
            return;
        }
        if (maxBet < minBet) {
            showResult("MaxBet must be >= MinBet.");
            return;
        }

        // Build the same Game object the backend already accepts for add/update.
        final Game game = new Game(
                name, provider, stars, votes,
                logo, minBet, maxBet, risk, hashKey);

        showResult("Sending game to Master...");
        runAsync(() -> managerService.addGame(game), (result, error) -> {
            if (error != null) {
                showResult("Error: " + error.getMessage());
            } else {
                showResult(result);
            }
        });
    }

    private void showResult(String message) {
        tvResult.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    private Double parseDouble(EditText field) {
        String raw = text(field);
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInt(EditText field) {
        String raw = text(field);
        if (raw.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
