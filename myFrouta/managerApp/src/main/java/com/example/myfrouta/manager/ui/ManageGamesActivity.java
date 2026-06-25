package com.example.myfrouta.manager.ui;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.example.myfrouta.manager.R;

/**
 * Manage existing games by name: remove/disable, enable, update risk, change min/max bet.
 * All actions go through ManagerService on a background thread; this class has no socket code.
 */
public class ManageGamesActivity extends BaseManagerActivity {

    private EditText etGameName;
    private EditText etRisk;
    private EditText etMinBet;
    private EditText etMaxBet;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_games);

        etGameName = findViewById(R.id.etGameName);
        etRisk = findViewById(R.id.etRisk);
        etMinBet = findViewById(R.id.etMinBet);
        etMaxBet = findViewById(R.id.etMaxBet);
        tvResult = findViewById(R.id.tvManageResult);

        Button btnRemove = findViewById(R.id.btnRemoveGame);
        Button btnEnable = findViewById(R.id.btnEnableGame);
        Button btnUpdateRisk = findViewById(R.id.btnUpdateRisk);
        Button btnChangeMin = findViewById(R.id.btnChangeMinBet);
        Button btnChangeMax = findViewById(R.id.btnChangeMaxBet);

        btnRemove.setOnClickListener(v -> {
            String name = text(etGameName);
            submit(() -> managerService.removeGame(name));
        });

        btnEnable.setOnClickListener(v -> {
            String name = text(etGameName);
            submit(() -> managerService.enableGame(name));
        });

        btnUpdateRisk.setOnClickListener(v -> {
            String name = text(etGameName);
            String risk = text(etRisk);
            submit(() -> managerService.updateRisk(name, risk));
        });

        btnChangeMin.setOnClickListener(v -> {
            String name = text(etGameName);
            Double minBet = parseDouble(etMinBet);
            if (minBet == null) {
                showResult("Please enter a valid min bet.");
                return;
            }
            submit(() -> managerService.changeMinBet(name, minBet));
        });

        btnChangeMax.setOnClickListener(v -> {
            String name = text(etGameName);
            Double maxBet = parseDouble(etMaxBet);
            if (maxBet == null) {
                showResult("Please enter a valid max bet.");
                return;
            }
            submit(() -> managerService.changeMaxBet(name, maxBet));
        });
    }

    /** Runs a String-returning service call in background and shows the message. */
    private void submit(final Background<String> action) {
        showResult("Working...");
        runAsync(action, (result, error) -> {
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
}
