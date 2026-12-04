package com.example.ck_mobile.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.ck_mobile.R;
import com.example.ck_mobile.utils.AuthSessionHelper;

/**
 * Public onboarding entry shown before authentication for signed-out users.
 * Both actions intentionally continue to the existing LoginActivity.
 */
public class OnboardingActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);
        AuthSessionHelper.applySystemBarInsets(findViewById(android.R.id.content));

        View continueButton = findViewById(R.id.btn_continue);
        View skipButton = findViewById(R.id.btn_skip);

        View.OnClickListener openLogin = view -> {
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        };

        continueButton.setOnClickListener(openLogin);
        skipButton.setOnClickListener(openLogin);
    }
}
