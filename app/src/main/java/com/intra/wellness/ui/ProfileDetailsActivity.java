package com.intra.wellness.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

public class ProfileDetailsActivity extends AppCompatActivity {

    private AuthManager authManager;

    private ShapeableImageView ivAccountAvatar;
    private ImageView ivHeaderAvatar;
    private ImageButton btnCameraUpload;
    private EditText etProfileName;
    private EditText etProfileEmail;
    private MaterialButton btnSaveProfile;
    private MaterialButton btnLogout;
    private BottomNavigationView bottomNavIntra;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    boolean success = ProfileHelper.saveAvatarFromUri(
                            this, uri, authManager.getUserId(), authManager.getEmail(), authManager.getAccessToken()
                    );
                    if (success) {
                        ProfileHelper.loadAvatar(this, ivAccountAvatar);
                        ProfileHelper.loadAvatar(this, ivHeaderAvatar);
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
        ivHeaderAvatar = findViewById(R.id.ivHeaderProfileAvatar);
        btnCameraUpload = findViewById(R.id.btnCameraUpload);
        etProfileName = findViewById(R.id.etProfileName);
        etProfileEmail = findViewById(R.id.etProfileEmail);
        btnSaveProfile = findViewById(R.id.btnSaveProfile);
        btnLogout = findViewById(R.id.btnLogout);
        bottomNavIntra = findViewById(R.id.bottomNavIntra);

        loadProfileData();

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

        if (bottomNavIntra != null) {
            bottomNavIntra.setSelectedItemId(R.id.nav_profile);
            bottomNavIntra.setOnItemSelectedListener(item -> {
                HapticHelper.performTactileFeedback(bottomNavIntra);
                int itemId = item.getItemId();
                if (itemId == R.id.nav_sanctuary) {
                    NavigationHelper.navigateTab(this, HomeDashboardActivity.class, NavigationHelper.TAB_PROFILE, NavigationHelper.TAB_SANCTUARY);
                    return true;
                } else if (itemId == R.id.nav_practices) {
                    NavigationHelper.navigateTab(this, SmallThingsDirectoryActivity.class, NavigationHelper.TAB_PROFILE, NavigationHelper.TAB_PRACTICES);
                    return true;
                } else if (itemId == R.id.nav_patterns) {
                    NavigationHelper.navigateTab(this, MyPatternsActivity.class, NavigationHelper.TAB_PROFILE, NavigationHelper.TAB_PATTERNS);
                    return true;
                } else if (itemId == R.id.nav_profile) {
                    return true;
                }
                return false;
            });
        }
    }

    private void loadProfileData() {
        if (etProfileEmail != null) {
            String email = authManager.getEmail();
            if (email != null && !email.isEmpty()) {
                etProfileEmail.setText(email);
            }
        }

        String savedName = ProfileHelper.getUserName(this);
        if (etProfileName != null) {
            etProfileName.setText(savedName);
        }

        ProfileHelper.loadAvatar(this, ivAccountAvatar);
        ProfileHelper.loadAvatar(this, ivHeaderAvatar);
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
        ProfileHelper.loadAvatar(this, ivHeaderAvatar);
    }
}
