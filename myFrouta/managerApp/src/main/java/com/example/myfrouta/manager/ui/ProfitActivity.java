package com.example.myfrouta.manager.ui;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.example.myfrouta.manager.R;

import java.util.Map;

import frout.GameProfitResult;

/**
 * Two reports: total profit per player, and profit per game for a provider.
 * Networking goes through ManagerService on a background thread.
 */
public class ProfitActivity extends BaseManagerActivity {

    private EditText etPlayerId;
    private EditText etProvider;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profit);

        etPlayerId = findViewById(R.id.etPlayerId);
        etProvider = findViewById(R.id.etProviderName);
        tvResult = findViewById(R.id.tvProfitResult);

        Button btnPlayerProfit = findViewById(R.id.btnPlayerProfit);
        Button btnProviderProfit = findViewById(R.id.btnProviderProfit);

        btnPlayerProfit.setOnClickListener(v -> onPlayerProfit());
        btnProviderProfit.setOnClickListener(v -> onProviderProfit());

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
    }

    private void onPlayerProfit() {
        final String playerId = text(etPlayerId);
        if (playerId.isEmpty()) {
            showResult("Please enter a player id.");
            return;
        }

        showResult("Loading...");
        runAsync(() -> managerService.getProfitPerPlayer(playerId), (profit, error) -> {
            if (error != null) {
                showResult("Error: " + error.getMessage());
            } else if (profit == null) {
                showResult("No profit data for player '" + playerId + "' (or Master unreachable).");
            } else {
                showResult("Player " + playerId + " total profit: " + profit);
            }
        });
    }

    private void onProviderProfit() {
        final String provider = text(etProvider);
        if (provider.isEmpty()) {
            showResult("Please enter a provider name.");
            return;
        }

        showResult("Loading...");
        runAsync(() -> managerService.getProfitPerProvider(provider), (result, error) -> {
            if (error != null) {
                showResult("Error: " + error.getMessage());
            } else if (result == null) {
                showResult("No profit data for provider '" + provider + "' (or Master unreachable).");
            } else {
                showResult(formatProviderProfit(provider, result));
            }
        });
    }

    private String formatProviderProfit(String provider, GameProfitResult result) {
        StringBuilder sb = new StringBuilder();
        sb.append("Profit per game for provider: ").append(provider).append("\n\n");
        for (Map.Entry<String, Double> entry : result.getProfitsPerGame().entrySet()) {
            sb.append(entry.getKey()).append(" -> ").append(entry.getValue()).append("\n");
        }
        sb.append("\nTOTAL PROFIT = ").append(result.getTotalProfit());
        return sb.toString();
    }

    private void showResult(String message) {
        tvResult.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
}
