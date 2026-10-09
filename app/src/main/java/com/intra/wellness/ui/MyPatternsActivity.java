package com.intra.wellness.ui;

import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

import java.text.DateFormatSymbols;
import java.util.Calendar;
import java.util.Map;

public class MyPatternsActivity extends AppCompatActivity {
    private PatternsHeatmapView heatmapView;
    private TextView monthTitle;
    private ImageView profileAvatar;
    private ChipGroup monthTabs;
    private CheckinDatabaseHelper db;
    private int selectedYear, selectedMonth;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_patterns);
        db = CheckinDatabaseHelper.getInstance(this);
        heatmapView = findViewById(R.id.heatmapView);
        monthTitle = findViewById(R.id.tvYearTitle);
        profileAvatar = findViewById(R.id.ivHeaderProfileAvatar);
        monthTabs = findViewById(R.id.monthTabs);
        buildMonthTabs();
        showSelectedMonth();

        if (profileAvatar != null) profileAvatar.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            startActivity(new android.content.Intent(this, ProfileDetailsActivity.class));
        });
        BottomNavigationView nav = findViewById(R.id.bottomNavIntra);
        if (nav != null) {
            NavigationHelper.initializeBottomNavigation(this, nav, NavigationHelper.TAB_PATTERNS);
            nav.setOnItemSelectedListener(item -> {
                HapticHelper.performTactileFeedback(nav);
                int id = item.getItemId();
                if (id == R.id.nav_sanctuary) NavigationHelper.navigateTab(this, HomeDashboardActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_SANCTUARY);
                else if (id == R.id.nav_practices) NavigationHelper.navigateTab(this, SmallThingsDirectoryActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_PRACTICES);
                else if (id == R.id.nav_menthra) NavigationHelper.navigateTab(this, ChatbotActivity.class, NavigationHelper.TAB_PATTERNS, NavigationHelper.TAB_MENTHRA);
                else return id == R.id.nav_patterns;
                return true;
            });
        }
    }

    private void buildMonthTabs() {
        if (monthTabs == null) return;
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(new AuthManager(this).getAccountCreatedAt());
        start.set(Calendar.DAY_OF_MONTH, 1);
        Calendar end = Calendar.getInstance();
        end.set(Calendar.DAY_OF_MONTH, 1);
        for (Calendar month = (Calendar) start.clone(); !month.after(end); month.add(Calendar.MONTH, 1)) {
            final int y = month.get(Calendar.YEAR), m = month.get(Calendar.MONTH);
            Chip chip = new Chip(this);
            chip.setText(new DateFormatSymbols().getMonths()[m] + " " + y);
            chip.setCheckable(true);
            chip.setId(ViewIds.monthChipId(y, m));
            monthTabs.addView(chip);
            chip.setOnClickListener(v -> selectMonth(y, m));
            if (y == end.get(Calendar.YEAR) && m == end.get(Calendar.MONTH)) {
                selectedYear = y;
                selectedMonth = m;
                chip.setChecked(true);
                final Chip latestChip = chip;
                android.view.View scroll = findViewById(R.id.monthTabsScroll);
                if (scroll != null) scroll.post(() -> scroll.scrollTo(latestChip.getRight(), 0));
            }
        }
    }

    private void selectMonth(int year, int month) {
        selectedYear = year;
        selectedMonth = month;
        showSelectedMonth();
    }

    private void showSelectedMonth() {
        if (monthTitle != null) monthTitle.setText(new DateFormatSymbols().getMonths()[selectedMonth] + " " + selectedYear);
        Map<String, String> data = db.getCheckinColorsByMonth(selectedYear, selectedMonth);
        if (heatmapView != null) heatmapView.setData(data, selectedYear, selectedMonth);
    }

    @Override protected void onResume() {
        super.onResume();
        if (profileAvatar != null) ProfileHelper.loadAvatar(this, profileAvatar);
        showSelectedMonth();
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (NavigationHelper.handleTabSwipe(this, event, NavigationHelper.TAB_PATTERNS)) return true;
        return super.dispatchTouchEvent(event);
    }

    private static final class ViewIds {
        static int monthChipId(int year, int month) { return 0x01000000 | ((year - 2000) * 12 + month); }
    }
}
