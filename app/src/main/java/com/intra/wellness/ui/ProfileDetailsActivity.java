package com.intra.wellness.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Toast;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.auth.ClerkAuthBridge;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.ProfileHelper;

public class ProfileDetailsActivity extends AppCompatActivity {

    private AuthManager authManager;

    private ShapeableImageView ivAccountAvatar;
    private ImageButton btnCameraUpload;
    private EditText etProfileName;
    private EditText etProfileEmail;
    private MaterialButton btnSaveProfile;
    private MaterialButton btnLogout;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    boolean success = ProfileHelper.saveAvatarFromUri(
                            this, uri, authManager.getUserId(), authManager.getEmail(), authManager.getAccessToken()
                    );
                    if (success) {
                        ProfileHelper.loadAvatar(this, ivAccountAvatar);
                        Toast.makeText(this, "Profile picture saved to device & Supabase!", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Failed to update profile picture", Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_details);

        authManager = new AuthManager(this);

        ivAccountAvatar = findViewById(R.id.ivAccountAvatar);
        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbarProfileDetails);
        toolbar.setNavigationOnClickListener(v -> { HapticHelper.performTactileFeedback(v); finish(); });
        btnCameraUpload = findViewById(R.id.btnCameraUpload);
        etProfileName = findViewById(R.id.etProfileName);
        etProfileEmail = findViewById(R.id.etProfileEmail);
        btnSaveProfile = findViewById(R.id.btnSaveProfile);
        btnLogout = findViewById(R.id.btnLogout);

        loadProfileData();
        refreshClerkEmail();

        if (btnCameraUpload != null) {
            btnCameraUpload.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                pickImageLauncher.launch("image/*");
            });
        }

        if (btnSaveProfile != null) {
            btnSaveProfile.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                saveProfileData();
            });
        }

        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                authManager.clearSession();
                Intent intent = new Intent(this, WelcomeAuthActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                finish();
            });
        }

    }

    private void loadProfileData() {
        if (etProfileEmail != null) {
            String email = authManager.getEmail();
            etProfileEmail.setText(email == null || email.trim().isEmpty()
                    ? "No email address on this account" : email.trim());
        }

        String savedName = ProfileHelper.getUserName(this);
        if (etProfileName != null) {
            etProfileName.setText(savedName);
        }

        ProfileHelper.loadAvatar(this, ivAccountAvatar);
        android.content.SharedPreferences demographics = getSharedPreferences("intra_profile_demographics", MODE_PRIVATE);
        TextView gender = findViewById(R.id.tvProfileGender);
        TextView age = findViewById(R.id.tvProfileAge);
        if (gender != null) gender.setText(demographics.getString("gender", "Not set"));
        if (age != null) {
            int baseAge = demographics.getInt("age_at_registration", -1);
            int baseYear = demographics.getInt("age_registration_year", -1);
            int currentAge = baseAge < 0 ? -1 : Math.min(120, baseAge + Math.max(0, java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - baseYear));
            age.setText(currentAge < 0 ? "Not set" : currentAge + " years");
        }
        TextView username = findViewById(R.id.tvProfileUsername);
        if (username != null) username.setVisibility(android.view.View.GONE);
    }

    private void refreshClerkEmail() {
        ClerkAuthBridge.refreshSupabaseToken(this, new ClerkAuthBridge.TokenCallback() {
            @Override public void onTokenReady(String supabaseToken) {
                if (isFinishing() || !authManager.updateAccessToken(supabaseToken)) return;
                ClerkAuthBridge.getPrimaryEmail(ProfileDetailsActivity.this,
                        new ClerkAuthBridge.EmailCallback() {
                            @Override public void onEmailReady(String email) {
                                authManager.updateAccountEmail(email);
                                runOnUiThread(() -> {
                                    if (!isFinishing() && etProfileEmail != null) etProfileEmail.setText(email);
                                });
                            }

                            @Override public void onFailure(String message) {
                                android.util.Log.w("ProfileDetails", "Could not refresh the Clerk account email");
                            }
                        });
            }

            @Override public void onFailure(String message) {
                android.util.Log.w("ProfileDetails", "Could not refresh Supabase session before profile sync");
            }
        });
    }

    private void saveProfileData() {
        String name = etProfileName != null ? etProfileName.getText().toString().trim() : "Intra Seeker";
        ProfileHelper.saveUserName(this, name, authManager.getUserId(), authManager.getEmail(), authManager.getAccessToken());
        Toast.makeText(this, "Profile saved and synced successfully!", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ProfileHelper.loadAvatar(this, ivAccountAvatar);
    }
}
