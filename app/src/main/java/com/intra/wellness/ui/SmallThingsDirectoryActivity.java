package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;

public class SmallThingsDirectoryActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practices);

        View cardMusic = findViewById(R.id.cardPracticeMusic);
        View cardChatGuide = findViewById(R.id.cardPracticeChatGuide);
        View cardWalk = findViewById(R.id.cardPracticeWalk);
        View cardBreathe = findViewById(R.id.cardPracticeBreathe);
        View cardVoiceCall = findViewById(R.id.cardPracticeVoiceCall);
        View cardAlarm = findViewById(R.id.cardPracticeAlarm);

        if (cardVoiceCall != null) {
            cardVoiceCall.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                NavigationHelper.openBottomUp(this, new Intent(this, VoiceCallActivity.class));
            });
        }
        if (cardAlarm != null) {
            cardAlarm.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                NavigationHelper.openBottomUp(this, new Intent(this, AlarmActivity.class));
            });
        }

        if (cardMusic != null) {
            cardMusic.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                Intent intent = new Intent(this, SpotifyHubActivity.class);
                NavigationHelper.openBottomUp(this, intent);
            });
        }

        if (cardChatGuide != null) {
            cardChatGuide.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                NavigationHelper.openBottomUp(this, new Intent(this, ChatbotActivity.class));
            });
        }

        if (cardWalk != null) {
            cardWalk.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                Intent intent = new Intent(this, SomaticWalkActivity.class);
                NavigationHelper.openBottomUp(this, intent);
            });
        }

        if (cardBreathe != null) {
            cardBreathe.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                Intent intent = new Intent(this, BoxBreathingActivity.class);
                NavigationHelper.openBottomUp(this, intent);
            });
        }

        bindPractice(R.id.cardPracticeAnxiety, BreathingPracticeActivity.class, "ANXIETY_BREATHE");
        bindPractice(R.id.cardPracticeGrounding, BreathingPracticeActivity.class, "STRESS_GROUNDING");
        bindPractice(R.id.cardPracticeEnergy, FocusTimerActivity.class, "ENERGY_BOOST");
        bindPractice(R.id.cardPracticeFocus, FocusTimerActivity.class, "FOCUS_TIMER");
        bindPractice(R.id.cardPracticeHydration, HydrationRitualActivity.class, "HYDRATION_RITUAL");
        bindPractice(R.id.cardPracticeReflect, GeneralVibeHubActivity.class, "MOOD_REFLECT");

        BottomNavigationView bottomNav = findViewById(R.id.bottomNavIntra);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_practices);
            bottomNav.setOnItemSelectedListener(item -> {
                HapticHelper.performTactileFeedback(bottomNav);
                int itemId = item.getItemId();
                if (itemId == R.id.nav_sanctuary) {
                    NavigationHelper.navigateTab(this, HomeDashboardActivity.class, NavigationHelper.TAB_PRACTICES, NavigationHelper.TAB_SANCTUARY);
                    return true;
                } else if (itemId == R.id.nav_practices) {
                    return true;
                } else if (itemId == R.id.nav_patterns) {
                    NavigationHelper.navigateTab(this, MyPatternsActivity.class, NavigationHelper.TAB_PRACTICES, NavigationHelper.TAB_PATTERNS);
                    return true;
                } else if (itemId == R.id.nav_profile) {
                    NavigationHelper.navigateTab(this, ProfileDetailsActivity.class, NavigationHelper.TAB_PRACTICES, NavigationHelper.TAB_PROFILE);
                    return true;
                }
                return false;
            });
        }
    }

    private void bindPractice(int cardId, Class<?> activityClass, String practiceType) {
        View card = findViewById(cardId);
        if (card == null) return;
        card.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            Intent intent = new Intent(this, activityClass);
            intent.putExtra("practice_type", practiceType);
            NavigationHelper.openBottomUp(this, intent);
        });
    }
}
