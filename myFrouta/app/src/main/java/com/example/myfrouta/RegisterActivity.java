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

import frout.Requests.AuthResponse;

// Registration screen: collects account fields and sends a RegisterRequest through AuthService.
public class RegisterActivity extends AppCompatActivity {

    private AuthService authService;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        overridePendingTransition(0, 0);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        authService = new AuthService();

        // Bind the image-based form controls from the registration layout.
        ImageView btnBack = findViewById(R.id.btnBack);
        TextView tvRegisterTitle = findViewById(R.id.tvRegisterTitle);

        EditText etNewUsername = findViewById(R.id.etNewUsername);
        EditText etNewEmail = findViewById(R.id.etNewEmail);
        EditText etNewPassword = findViewById(R.id.etNewPassword);
        EditText etNewPhone = findViewById(R.id.etNewPhone);
        EditText etNewAddress = findViewById(R.id.etNewAddress);
        EditText etNewBirthDate = findViewById(R.id.etNewBirthDate);

        ImageView btnRegister = findViewById(R.id.btnLogin);

        addPressAnimation(btnBack);
        btnBack.setOnClickListener(v -> finish());

        // Start hidden, then stagger the fields into view for a softer transition.
        tvRegisterTitle.setAlpha(0f);
        etNewUsername.setAlpha(0f);
        etNewEmail.setAlpha(0f);
        etNewPassword.setAlpha(0f);
        etNewPhone.setAlpha(0f);
        etNewAddress.setAlpha(0f);
        etNewBirthDate.setAlpha(0f);
        btnRegister.setAlpha(0f);
        btnBack.setAlpha(0f);

        tvRegisterTitle.animate().alpha(1f).setDuration(250).start();

        btnBack.animate().alpha(1f).setDuration(300).start();

        etNewUsername.animate().alpha(1f).setDuration(300).setStartDelay(100).start();
        etNewEmail.animate().alpha(1f).setDuration(300).setStartDelay(150).start();
        etNewPassword.animate().alpha(1f).setDuration(300).setStartDelay(200).start();

        etNewPhone.animate().alpha(1f).setDuration(500).setStartDelay(300).start();
        etNewAddress.animate().alpha(1f).setDuration(500).setStartDelay(350).start();
        etNewBirthDate.animate().alpha(1f).setDuration(500).setStartDelay(400).start();

        btnRegister.animate().alpha(1f).setDuration(500).setStartDelay(500).start();

        btnRegister.setOnClickListener(v -> {
            // Collect strings once so validation and request creation use the same values.
            String username = etNewUsername.getText().toString().trim();
            String email = etNewEmail.getText().toString().trim();
            String password = etNewPassword.getText().toString().trim();
            String phone = etNewPhone.getText().toString().trim();
            String address = etNewAddress.getText().toString().trim();
            String birthDate = etNewBirthDate.getText().toString().trim();

            // The backend requires every registration field, so fail fast on missing input.
            if (username.isEmpty() || email.isEmpty() || password.isEmpty()
                    || phone.isEmpty() || address.isEmpty() || birthDate.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            btnRegister.setEnabled(false);
            btnRegister.setAlpha(0.55f);
            Toast.makeText(this, "Registering...", Toast.LENGTH_SHORT).show();

            new Thread(() -> {
                // Keep the socket call off the UI thread; Android will otherwise freeze the screen.
                AuthResponse response;

                try {
                    response = authService.register(
                            username,
                            email,
                            password,
                            phone,
                            address,
                            birthDate
                    );
                } catch (Exception e) {
                    response = new AuthResponse(false, "Register failed: " + e.getMessage(), null, username);
                }

                AuthResponse finalResponse = response != null
                        ? response
                        : new AuthResponse(false, "Could not connect to server", null, username);

                runOnUiThread(() -> {
                    // Re-enable the button and show the backend result after the request completes.
                    btnRegister.setEnabled(true);
                    btnRegister.setAlpha(1f);
                    Toast.makeText(this, finalResponse.getMessage(), Toast.LENGTH_SHORT).show();

                    if (finalResponse.isSuccess()) {
                        // Return to login and prefill the username that was just registered.
                        Intent intent = new Intent(RegisterActivity.this, LoginActivity.class);
                        intent.putExtra("PREFILL_USERNAME", finalResponse.getUsername());
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(intent);
                        overridePendingTransition(0, 0);
                        finish();
                    }
                });
            }).start();
        });
    }

    private void addPressAnimation(ImageView view) {
        // Gives image buttons visible touch feedback.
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
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
