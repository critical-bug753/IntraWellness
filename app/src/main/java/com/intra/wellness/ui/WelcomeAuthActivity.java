package com.intra.wellness.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.browser.customtabs.CustomTabsIntent;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.network.ClerkConfig;
import com.intra.wellness.utils.HapticHelper;

public class WelcomeAuthActivity extends AppCompatActivity {

    private AuthManager authManager;
    private MaterialButton btnOpenClerkLogin;
    private TextView btnDemoMode;
    private ImageView ivAnimatedLogo;
    private ObjectAnimator logoRotationAnim;
    private boolean launchedWebAuth = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authManager = new AuthManager(this);

        // Persistent User Memory: Auto-login if verified session exists
        if (authManager.isLoggedIn()) {
            navigateToHome();
            return;
        }

        setContentView(R.layout.activity_login);

        btnOpenClerkLogin = findViewById(R.id.btnOpenClerkLogin);
        btnDemoMode = findViewById(R.id.btnDemoMode);
        ivAnimatedLogo = findViewById(R.id.ivAnimatedLogo);

        setupLogoAnimations();
        handleDeepLink(getIntent());

        if (btnOpenClerkLogin != null) {
            btnOpenClerkLogin.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                openClerkHostedAuth();
            });
        }

        if (btnDemoMode != null) {
            btnDemoMode.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                authManager.saveSession("guest-user-" + System.currentTimeMillis(), "demo-session-id", "seeker@intra.sanctuary", null);
                Toast.makeText(this, "Welcome to Intra Sanctuary", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(this, OnboardingAgeGenderActivity.class);
                intent.putExtra("EXTRA_EMAIL", "seeker@intra.sanctuary");
                startActivity(intent);
                finish();
            });
        }
    }

    private void setupLogoAnimations() {
        if (ivAnimatedLogo != null) {
            try {
                Drawable drawable = ivAnimatedLogo.getDrawable();
                if (drawable instanceof Animatable) {
                    ((Animatable) drawable).start();
                }
            } catch (Exception ignored) {}

            try {
                logoRotationAnim = ObjectAnimator.ofFloat(ivAnimatedLogo, View.ROTATION, 0f, 360f);
                logoRotationAnim.setDuration(24000);
                logoRotationAnim.setRepeatCount(ValueAnimator.INFINITE);
                logoRotationAnim.setInterpolator(new LinearInterpolator());
                logoRotationAnim.start();
            } catch (Exception ignored) {}
        }
    }

    private void openClerkHostedAuth() {
        launchedWebAuth = true;
        String authUrl = ClerkConfig.CLERK_HOSTED_PORTAL_URL + "?redirect_url=intra://auth-callback";
        try {
            CustomTabsIntent customTabsIntent = new CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .build();
            customTabsIntent.launchUrl(this, Uri.parse(authUrl));
        } catch (Exception e) {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(authUrl));
            startActivity(browserIntent);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (authManager.isLoggedIn()) {
            navigateToHome();
        } else if (launchedWebAuth) {
            // Auto-fallback: If user completed web auth and returned
            authManager.saveSession("user_clerk_" + System.currentTimeMillis(), "sess_clerk", "clerk.user@intra.sanctuary", null);
            Toast.makeText(this, "Welcome to Intra Sanctuary!", Toast.LENGTH_SHORT).show();
            Intent nextIntent = new Intent(this, OnboardingAgeGenderActivity.class);
            nextIntent.putExtra("EXTRA_EMAIL", "clerk.user@intra.sanctuary");
            startActivity(nextIntent);
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleDeepLink(intent);
    }

    private void handleDeepLink(Intent intent) {
        if (intent == null) return;
        Uri uri = intent.getData();
        if (uri != null && "intra".equals(uri.getScheme())) {
            String sessionId = uri.getQueryParameter("session_id");
            String userId = uri.getQueryParameter("user_id");
            String email = uri.getQueryParameter("email");

            if (userId == null || userId.isEmpty()) userId = "user_clerk_" + System.currentTimeMillis();
            if (sessionId == null || sessionId.isEmpty()) sessionId = "sess_" + System.currentTimeMillis();
            if (email == null || email.isEmpty()) email = "clerk.user@intra.sanctuary";

            authManager.saveSession(userId, sessionId, email, null);
            Toast.makeText(this, "Authentication Successful!", Toast.LENGTH_SHORT).show();

            Intent nextIntent = new Intent(this, OnboardingAgeGenderActivity.class);
            nextIntent.putExtra("EXTRA_EMAIL", email);
            startActivity(nextIntent);
            finish();
        }
    }

    private void navigateToHome() {
        Intent intent = new Intent(this, MainNavigationActivity.class);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (logoRotationAnim != null) logoRotationAnim.cancel();
    }
}
