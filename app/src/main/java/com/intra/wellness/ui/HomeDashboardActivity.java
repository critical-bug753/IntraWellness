package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.models.AiRecommendation;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

public class HomeDashboardActivity extends AppCompatActivity implements HabitEntryModalBottomSheet.OnCheckinCompletedListener {

    private AuthManager authManager;
    private CheckinDatabaseHelper dbHelper;

    private TextView tvGreeting;
    private ImageView ivProfileAvatar;
    private View cardTriggerCheckin;
    private MaterialButton btnStartDailyCheckin;
    private View cardConsciousBreathing;
    private MaterialButton btnBeginBreathing;
    private BottomNavigationView bottomNavIntra;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        authManager = new AuthManager(this);
        dbHelper = CheckinDatabaseHelper.getInstance(this);

        initViews();
        setupListeners();
        updateCheckinButtonState();
    }

    private void initViews() {
        tvGreeting = findViewById(R.id.tvGreeting);
        ivProfileAvatar = findViewById(R.id.ivHeaderProfileAvatar);
        cardTriggerCheckin = findViewById(R.id.cardTriggerCheckin);
        btnStartDailyCheckin = findViewById(R.id.btnStartDailyCheckin);
        cardConsciousBreathing = findViewById(R.id.cardConsciousBreathing);
        btnBeginBreathing = findViewById(R.id.btnBeginBreathing);
        bottomNavIntra = findViewById(R.id.bottomNavIntra);
    }

    private void updateCheckinButtonState() {
        if (btnStartDailyCheckin != null) {
            if (dbHelper.isCheckinAvailable()) {
                btnStartDailyCheckin.setText("Start Daily Check-in →");
                btnStartDailyCheckin.setAlpha(1.0f);
            } else {
                long hoursLeft = dbHelper.getHoursUntilNextCheckin();
                btnStartDailyCheckin.setText("Check-in Done (" + hoursLeft + "h left) ✓");
                btnStartDailyCheckin.setAlpha(0.85f);
            }
        }
        if (ivProfileAvatar != null) {
            ProfileHelper.loadAvatar(this, ivProfileAvatar);
        }
    }

    private void setupListeners() {
        View.OnClickListener openCheckinListener = v -> {
            HapticHelper.performTactileFeedback(v);
            if (dbHelper.isCheckinAvailable()) {
                HabitEntryModalBottomSheet modal = new HabitEntryModalBottomSheet();
                modal.setOnCheckinCompletedListener(this);
                modal.show(getSupportFragmentManager(), "HabitEntryModal");
            } else {
                long hours = dbHelper.getHoursUntilNextCheckin();
                Toast.makeText(this, "Today's check-in is complete! Next check-in in " + hours + " hours.", Toast.LENGTH_LONG).show();
            }
        };

        if (btnStartDailyCheckin != null) btnStartDailyCheckin.setOnClickListener(openCheckinListener);
        if (cardTriggerCheckin != null) cardTriggerCheckin.setOnClickListener(openCheckinListener);

        View.OnClickListener openBreathingListener = v -> {
            HapticHelper.performTactileFeedback(v);
            if (dbHelper.getLastCheckinTimestamp() == 0) {
                new AlertDialog.Builder(this)
                        .setTitle("Daily Check-in Required")
                        .setMessage("Please complete your mindful check-in first so your breathwork soundscape harmonizes with your current mood.")
                        .setPositiveButton("Check In Now", (dialog, which) -> {
                            HabitEntryModalBottomSheet modal = new HabitEntryModalBottomSheet();
                            modal.setOnCheckinCompletedListener(this);
                            modal.show(getSupportFragmentManager(), "HabitEntryModal");
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            } else {
                Intent intent = new Intent(this, BoxBreathingActivity.class);
                NavigationHelper.openBottomUp(this, intent);
            }
        };

        if (btnBeginBreathing != null) btnBeginBreathing.setOnClickListener(openBreathingListener);
        if (cardConsciousBreathing != null) cardConsciousBreathing.setOnClickListener(openBreathingListener);

        if (ivProfileAvatar != null) {
            ivProfileAvatar.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                NavigationHelper.navigateTab(this, ProfileDetailsActivity.class, NavigationHelper.TAB_SANCTUARY, NavigationHelper.TAB_PROFILE);
            });
        }

        if (bottomNavIntra != null) {
            bottomNavIntra.setSelectedItemId(R.id.nav_sanctuary);
            bottomNavIntra.setOnItemSelectedListener(item -> {
                HapticHelper.performTactileFeedback(bottomNavIntra);
                int itemId = item.getItemId();
                if (itemId == R.id.nav_sanctuary) {
                    return true;
                } else if (itemId == R.id.nav_practices) {
                    NavigationHelper.navigateTab(this, SmallThingsDirectoryActivity.class, NavigationHelper.TAB_SANCTUARY, NavigationHelper.TAB_PRACTICES);
                    return true;
                } else if (itemId == R.id.nav_patterns) {
                    NavigationHelper.navigateTab(this, MyPatternsActivity.class, NavigationHelper.TAB_SANCTUARY, NavigationHelper.TAB_PATTERNS);
                    return true;
                } else if (itemId == R.id.nav_profile) {
                    NavigationHelper.navigateTab(this, ProfileDetailsActivity.class, NavigationHelper.TAB_SANCTUARY, NavigationHelper.TAB_PROFILE);
                    return true;
                }
                return false;
            });
        }
    }

    @Override
    public void onRecommendationReceived(AiRecommendation recommendation) {
        updateCheckinButtonState();
        if (recommendation != null && recommendation.treatmentTitle != null) {
            Toast.makeText(this, "AI Soundscape Harmonized: " + recommendation.treatmentTitle, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateCheckinButtonState();
    }
}
