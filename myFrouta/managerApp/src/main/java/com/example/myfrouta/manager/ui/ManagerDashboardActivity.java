package com.example.myfrouta.manager.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

/** Entry screen of the manager panel. */
public class ManagerDashboardActivity extends BaseManagerActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(com.example.myfrouta.manager.R.layout.activity_manager_dashboard);

        Button btnAddGame = findViewById(com.example.myfrouta.manager.R.id.btnAddGame);
        Button btnProfits = findViewById(com.example.myfrouta.manager.R.id.btnProfits);

        btnAddGame.setOnClickListener(v ->
                startActivity(new Intent(this, AddGameActivity.class)));

        btnProfits.setOnClickListener(v ->
                startActivity(new Intent(this, ProfitActivity.class)));
    }
}