package com.intra.wellness.ui;

import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.intra.wellness.R;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

import java.util.Calendar;
import java.util.Map;

public class MyPatternsActivity extends AppCompatActivity {

    private PatternsHeatmapView heatmapView;
    private TextView tvYearTitle;
    private TextView tvActiveMoodGist;
    private ImageView ivProfileAvatar;
    private CheckinDatabaseHelper dbHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_patterns);

        dbHelper = CheckinDatabaseHelper.getInstance(this);

        heatmapView = findViewById(R.id.heatmapView);
        tvYearTitle = findViewById(R.id.tvYearTitle);
        tvActiveMoodGist = findViewById(R.id.tvActiveMoodGist);
        ivProfileAvatar = findViewById(R.id.ivHeaderProfileAvatar);

        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        if (tvYearTitle != null) {
            tvYearTitle.setText(currentYear + " Year Flow");
        }

        loadData(currentYear);

        if (ivProfileAvatar != null) {
            ivProfileAvatar.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                NavigationHelper.navigateTab(this, ProfileDetailsActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_PROFILE);
            });
        }

        BottomNavigationView bottomNav = findViewById(R.id.bottomNavIntra);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_patterns);
            bottomNav.setOnItemSelectedListener(item -> {
                HapticHelper.performTactileFeedback(bottomNav);
                int itemId = item.getItemId();
                if (itemId == R.id.nav_sanctuary) {
                    NavigationHelper.navigateTab(this, HomeDashboardActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_SANCTUARY);
                    return true;
                } else if (itemId == R.id.nav_practices) {
                    NavigationHelper.navigateTab(this, SmallThingsDirectoryActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_PRACTICES);
                    return true;
                } else if (itemId == R.id.nav_patterns) {
                    return true;
                } else if (itemId == R.id.nav_profile) {
                    NavigationHelper.navigateTab(this, ProfileDetailsActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_PROFILE);
                    return true;
                }
                return false;
            });
        }
    }

    private void loadData(int year) {
        Map<String, String> checkins = dbHelper.getCheckinColorsByYear(year);
        if (heatmapView != null) {
            heatmapView.setData(checkins, year);
        }
        if (tvActiveMoodGist != null) {
            String dominant = dbHelper.getLatestMoodGist();
            tvActiveMoodGist.setText(dominant);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        int currentYear = Calendar.getInstance().get(Calendar.YEAR);
        loadData(currentYear);
        if (ivProfileAvatar != null) {
            ProfileHelper.loadAvatar(this, ivProfileAvatar);
        }
    }
}
