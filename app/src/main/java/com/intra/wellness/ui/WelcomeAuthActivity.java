package com.intra.wellness.ui;

import android.content.Intent;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.auth.ClerkAuthBridge;
import com.intra.wellness.utils.HapticHelper;

public class WelcomeAuthActivity extends AppCompatActivity {

    private AuthManager authManager;
    private MaterialButton btnOpenClerkLogin;
    private TextView btnDemoMode;
    private ImageView ivAnimatedLogo;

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

        }
    }

    private void openClerkHostedAuth() {
        Log.d("ClerkHostedAuth", "Starting Clerk native hosted-auth handoff.");
        ClerkAuthBridge.startHostedAuth(this, new ClerkAuthBridge.Callback() {
            @Override public void onSessionReady(String sessionId, String supabaseToken, String clerkSessionToken, String email) {
                completeClerkSession(sessionId, supabaseToken, clerkSessionToken, email);
            }

            @Override public void onFailure(String message) {
                runOnUiThread(() -> Toast.makeText(WelcomeAuthActivity.this,
                        message, Toast.LENGTH_LONG).show());
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.d("ClerkHostedAuth", "App resumed; authenticated session available=" + authManager.isLoggedIn()
                + ", Clerk hosted auth activity resumed.");
        if (authManager.isLoggedIn()) {
            navigateToHome();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri callbackUri = intent == null ? null : intent.getData();
        Log.d("ClerkHostedAuth", "onNewIntent callback received=" + (callbackUri != null)
                + (callbackUri == null ? "" : ", scheme=" + callbackUri.getScheme() + ", host=" + callbackUri.getHost()));
        if (callbackUri != null && "clerk".equals(callbackUri.getScheme())) {
            ClerkAuthBridge.handleCallback(this, callbackUri);
        } else {
            handleDeepLink(intent);
        }
    }

    private void handleDeepLink(Intent intent) {
        if (intent == null) return;
        Uri uri = intent.getData();
        if (uri != null && "intra".equals(uri.getScheme())) {
            String sessionId = uri.getQueryParameter("__clerk_created_session");
            if (sessionId == null || sessionId.isEmpty()) sessionId = uri.getQueryParameter("session_id");
            String userId = uri.getQueryParameter("user_id");
            String email = uri.getQueryParameter("email");
            String status = uri.getQueryParameter("__clerk_status");
            Log.d("ClerkHostedAuth", "Deep link parsed; status=" + status + ", sessionPresent="
                    + (sessionId != null && !sessionId.isEmpty()));
            if (sessionId == null || sessionId.isEmpty()) {
                Toast.makeText(this, "Clerk did not return an authenticated session. Please try signing in again.", Toast.LENGTH_LONG).show();
                return;
            }
            final String accountEmail = email == null ? "" : email;
            completeLegacyClerkSession(sessionId, accountEmail);
        }
    }

    private void completeLegacyClerkSession(String sessionId, String emailHint) {
        completeClerkSession(sessionId, null, emailHint);
    }

    private void completeClerkSession(String sessionId, String supabaseToken, String emailHint) {
        completeClerkSession(sessionId, supabaseToken, null, emailHint);
    }

    private void completeClerkSession(String sessionId, String supabaseToken, String clerkSessionToken, String emailHint) {
        AuthManager.AuthCallback callback = new AuthManager.AuthCallback() {
            @Override public void onSuccess(String verifiedUserId, String token) {
                runOnUiThread(() -> {
                    Toast.makeText(WelcomeAuthActivity.this, "Authentication successful.", Toast.LENGTH_SHORT).show();
                    Intent nextIntent = new Intent(WelcomeAuthActivity.this, OnboardingAgeGenderActivity.class);
                    String signedInEmail = authManager.getEmail();
                    nextIntent.putExtra("EXTRA_EMAIL", signedInEmail == null || signedInEmail.isEmpty()
                            ? emailHint : signedInEmail);
                    startActivity(nextIntent);
                    finish();
                });
            }
            @Override public void onVerificationRequired(String identifier, String signUpId) { }
            @Override public void onError(String errorMessage) {
                runOnUiThread(() -> Toast.makeText(WelcomeAuthActivity.this, errorMessage, Toast.LENGTH_LONG).show());
            }
        };
        if (supabaseToken == null) {
            authManager.completeHostedSession(sessionId, emailHint, callback);
        } else if (clerkSessionToken != null) {
            authManager.completeHostedSession(sessionId, emailHint, supabaseToken, clerkSessionToken, callback);
        } else {
            authManager.completeHostedSession(sessionId, emailHint, supabaseToken, callback);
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
    }
}
