package com.intra.wellness.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.ProfileHelper;

import java.text.DateFormatSymbols;
import java.util.Calendar;
import java.util.Map;

public class PatternFragment extends CoreTabFragment {
    private PatternsHeatmapView heatmapView;
    private TextView monthTitle;
    private ImageView profileAvatar;
    private ChipGroup monthTabs;
    private CheckinDatabaseHelper db;
    private int selectedYear, selectedMonth;

    @Override protected int contentLayout() { return R.layout.activity_patterns; }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = CheckinDatabaseHelper.getInstance(requireContext());
        heatmapView = view.findViewById(R.id.heatmapView);
        monthTitle = view.findViewById(R.id.tvYearTitle);
        profileAvatar = view.findViewById(R.id.ivHeaderProfileAvatar);
        monthTabs = view.findViewById(R.id.monthTabs);
        buildMonthTabs();
        showSelectedMonth();
        if (profileAvatar != null) profileAvatar.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            startActivity(new android.content.Intent(requireContext(), ProfileDetailsActivity.class));
        });
    }

    private void buildMonthTabs() {
        if (monthTabs == null) return;
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(new AuthManager(requireContext()).getAccountCreatedAt());
        start.set(Calendar.DAY_OF_MONTH, 1);
        Calendar end = Calendar.getInstance();
        end.set(Calendar.DAY_OF_MONTH, 1);
        for (Calendar month = (Calendar) start.clone(); !month.after(end); month.add(Calendar.MONTH, 1)) {
            final int year = month.get(Calendar.YEAR), monthIndex = month.get(Calendar.MONTH);
            Chip chip = new Chip(requireContext());
            chip.setText(new DateFormatSymbols().getMonths()[monthIndex] + " " + year);
            chip.setCheckable(true);
            chip.setId(monthChipId(year, monthIndex));
            monthTabs.addView(chip);
            chip.setOnClickListener(v -> selectMonth(year, monthIndex));
            if (year == end.get(Calendar.YEAR) && monthIndex == end.get(Calendar.MONTH)) {
                selectedYear = year;
                selectedMonth = monthIndex;
                chip.setChecked(true);
                View scroll = getView() == null ? null : getView().findViewById(R.id.monthTabsScroll);
                if (scroll != null) scroll.post(() -> scroll.scrollTo(chip.getRight(), 0));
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

    @Override public void onResume() {
        super.onResume();
        if (profileAvatar != null) ProfileHelper.loadAvatar(requireContext(), profileAvatar);
        showSelectedMonth();
    }

    private static int monthChipId(int year, int month) { return 0x01000000 | ((year - 2000) * 12 + month); }
}
