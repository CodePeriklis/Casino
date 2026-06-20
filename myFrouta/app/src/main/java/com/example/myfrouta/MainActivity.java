package com.example.myfrouta;

import android.content.Intent;
import android.os.Bundle;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

// First screen of the app. It shows the splash/landing art and routes the user to login.
public class MainActivity extends AppCompatActivity {

    private TextView tvPressLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.starting_screen);

        tvPressLogin = findViewById(R.id.tvPressLogin);

        // The starting screen artwork is fixed-position, so the prompt is placed manually over it.
        tvPressLogin.setX(120f);
        tvPressLogin.setY(650f);

        // Blinking makes the tap target obvious without adding another button asset.
        Animation blink = AnimationUtils.loadAnimation(this, R.anim.blink);
        tvPressLogin.startAnimation(blink);

        // Any tap on the root screen starts the authentication flow.
        findViewById(R.id.rootLayout).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, LoginActivity.class)));
        overridePendingTransition(0, 0);//κανει swipe animation στο default
    }
}
