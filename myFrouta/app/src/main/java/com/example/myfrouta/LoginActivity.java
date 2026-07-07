package com.example.myfrouta;

import android.content.Intent;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.myfrouta.network.AuthService;
import com.example.myfrouta.util.SessionManager;


import frout.Requests.AuthResponse;

// Login screen: validates credentials, sends LoginRequest, then opens the player home on success.
public class LoginActivity extends AppCompatActivity {

    private AuthService authService;
    private EditText etUsername;
    private EditText etPassword;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        overridePendingTransition(0, 0);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        authService = new AuthService();

        ImageView btnBack = findViewById(R.id.btnBack);
        ImageView btnLogin = findViewById(R.id.btnLogin);
        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        TextView tvRegister = findViewById(R.id.tvRegister);

        // If registration just succeeded, prefill the username to reduce retyping.
        applyPrefillUsername(getIntent());

        addPressAnimation(btnBack);

        btnBack.setOnClickListener(v -> finish());

        btnLogin.setOnClickListener(v -> {
            String username = etUsername.getText().toString().trim();
            String password = etPassword.getText().toString().trim();

            // Keep empty requests away from the backend and give immediate feedback.
            if (username.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Please fill username and password", Toast.LENGTH_SHORT).show();
                return;
            }

            // Network work happens on a background thread; the button is disabled to avoid duplicates.
            btnLogin.setEnabled(false);
            btnLogin.setAlpha(0.55f);

            new Thread(() -> {
                AuthResponse response;
                try {
                    response = authService.login(username, password);
                } catch (Exception e) {
                    response = new AuthResponse(false, "Login failed: " + e.getMessage(), null, username);
                }

                AuthResponse finalResponse = response != null
                        ? response
                        : new AuthResponse(false, "Could not connect to server", null, username);
                runOnUiThread(() -> {
                    // All view updates must return to the Android main thread.
                    btnLogin.setEnabled(true);
                    btnLogin.setAlpha(1f);

                    Toast.makeText(this, finalResponse.getMessage(), Toast.LENGTH_SHORT).show();

                    if (finalResponse.isSuccess()) {
                        SessionManager.saveSession(
                                LoginActivity.this,
                                finalResponse.getPlayerId(),
                                finalResponse.getUsername()
                        );

                        Intent intent = new Intent(LoginActivity.this, PlayerActivity.class);
                        intent.putExtra("PLAYER_ID", finalResponse.getPlayerId());
                        intent.putExtra("USERNAME", finalResponse.getUsername());
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        startActivity(intent);
                        overridePendingTransition(0, 0);
                        finish();
                    }
                });
            }).start();
        });

        tvRegister.setOnClickListener(v -> {
            // Registration is a separate Activity but returns here with PREFILL_USERNAME on success.
            startActivity(new Intent(LoginActivity.this, RegisterActivity.class));
            overridePendingTransition(0, 0);
        });

        // Fade in the form so the static image-based screen feels less abrupt.
        etUsername.setAlpha(0f);
        etPassword.setAlpha(0f);
        btnLogin.setAlpha(0f);
        tvRegister.setAlpha(0f);
        btnBack.setAlpha(0f);

        etUsername.animate().alpha(1f).setDuration(300).start();
        etPassword.animate().alpha(1f).setDuration(300).start();

        btnBack.animate().alpha(1f).setDuration(300).start();
        btnLogin.animate().alpha(1f).setDuration(500).setStartDelay(300).start();
        tvRegister.animate().alpha(1f).setDuration(500).setStartDelay(300).start();
    }

    private void addPressAnimation(ImageView view) {
        // Small scale feedback for image-based buttons that do not have a native pressed state.
        view.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {

                case MotionEvent.ACTION_DOWN:
                    v.animate()
                            .scaleX(0.85f)
                            .scaleY(0.85f)
                            .setDuration(100)
                            .start();
                    break;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(100)
                            .start();
                    break;
            }

            return false;
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // Handles the case where RegisterActivity reuses an existing LoginActivity instance.
        applyPrefillUsername(intent);
    }

    private void applyPrefillUsername(Intent intent) {
        // Guard against early calls before views are bound.
        if (intent == null || etUsername == null || etPassword == null) {
            return;
        }

        String prefillUsername = intent.getStringExtra("PREFILL_USERNAME");
        if (prefillUsername != null && !prefillUsername.trim().isEmpty()) {
            etUsername.setText(prefillUsername.trim());
            etUsername.setSelection(etUsername.getText().length());
            etPassword.requestFocus();
        }
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
