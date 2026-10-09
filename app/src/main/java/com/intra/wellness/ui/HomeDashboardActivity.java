package com.intra.wellness.ui;

import android.os.Bundle;
import android.content.Intent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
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
import com.intra.wellness.music.IntraMusicPlayer;
import com.intra.wellness.music.YouTubeTrack;
import com.intra.wellness.ui.custom.AudioEqualizerView;

public class HomeDashboardActivity extends AppCompatActivity implements HabitEntryModalBottomSheet.OnCheckinCompletedListener, IntraMusicPlayer.PlayerListener {

    private AuthManager authManager;
    private CheckinDatabaseHelper dbHelper;

    private TextView tvGreeting;
    private ImageView ivProfileAvatar;
    private View cardTriggerCheckin;
    private MaterialButton btnStartDailyCheckin;
    private ImageButton btnTuneInPlayPause;
    private AudioEqualizerView tuneInEqualizer;
    private BottomNavigationView bottomNavIntra;
    private IntraMusicPlayer musicPlayer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        if (android.os.Build.VERSION.SDK_INT >= 33
                && androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 812);
        }

        authManager = new AuthManager(this);
        dbHelper = CheckinDatabaseHelper.getInstance(this);
        musicPlayer = IntraMusicPlayer.getInstance();

        initViews();
        setupListeners();
        musicPlayer.addListener(this);
        updateCheckinButtonState();
    }

    private void initViews() {
        tvGreeting = findViewById(R.id.tvGreeting);
        ivProfileAvatar = findViewById(R.id.ivHeaderProfileAvatar);
        cardTriggerCheckin = findViewById(R.id.cardTriggerCheckin);
        btnStartDailyCheckin = findViewById(R.id.btnStartDailyCheckin);
        btnTuneInPlayPause = findViewById(R.id.btnTuneInPlayPause);
        tuneInEqualizer = findViewById(R.id.tuneInEqualizer);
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

        View.OnClickListener openMusicPlayer = v -> {
            HapticHelper.performTactileFeedback(v);
            NavigationHelper.openBottomUp(this, new Intent(this, MusicPlayerActivity.class));
        };
        View tuneInCard = findViewById(R.id.cardTuneInAudio);
        if (tuneInCard != null) tuneInCard.setOnClickListener(openMusicPlayer);
        if (btnTuneInPlayPause != null) btnTuneInPlayPause.setOnClickListener(openMusicPlayer);

        if (ivProfileAvatar != null) {
            ivProfileAvatar.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                NavigationHelper.openBottomUp(this, new Intent(this, ProfileDetailsActivity.class));
            });
        }

        if (bottomNavIntra != null) {
            NavigationHelper.initializeBottomNavigation(this, bottomNavIntra, NavigationHelper.TAB_SANCTUARY);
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
                } else if (itemId == R.id.nav_menthra) {
                    NavigationHelper.navigateTab(this, ChatbotActivity.class, NavigationHelper.TAB_SANCTUARY, NavigationHelper.TAB_MENTHRA);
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
        if (musicPlayer != null && tuneInEqualizer != null) {
            tuneInEqualizer.setPlaying(musicPlayer.isPlaying());
        }
    }

    @Override protected void onDestroy() {
        if (musicPlayer != null) musicPlayer.removeListener(this);
        super.onDestroy();
    }

    @Override public void onSearchResults(String query, java.util.List<YouTubeTrack> tracks) { }
    @Override public void onSearchError(String query, String error) { }
    @Override public void onTrackChanged(YouTubeTrack track) { }
    @Override public void onPlaybackStateChanged(boolean isPlaying) {
        runOnUiThread(() -> { if (tuneInEqualizer != null) tuneInEqualizer.setPlaying(isPlaying); });
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (NavigationHelper.handleTabSwipe(this, event, NavigationHelper.TAB_SANCTUARY)) return true;
        return super.dispatchTouchEvent(event);
    }
}
