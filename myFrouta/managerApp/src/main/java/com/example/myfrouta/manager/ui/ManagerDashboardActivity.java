package com.example.myfrouta.manager.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageButton;

/** Entry screen of the manager panel. */
public class ManagerDashboardActivity extends BaseManagerActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(com.example.myfrouta.manager.R.layout.activity_manager_dashboard);

        Button btnAddGame = findViewById(com.example.myfrouta.manager.R.id.btnAddGame);
        Button btnProfits = findViewById(com.example.myfrouta.manager.R.id.btnProfits);
        ImageButton btnManagerLogout = findViewById(com.example.myfrouta.manager.R.id.btnManagerLogout);

        btnAddGame.setOnClickListener(v ->
                startActivity(new Intent(this, AddGameActivity.class)));

        btnProfits.setOnClickListener(v ->
                startActivity(new Intent(this, ProfitActivity.class)));

        btnManagerLogout.setOnClickListener(v -> logoutManager());
    }

    private void logoutManager() {
        finishAffinity();
    }
}