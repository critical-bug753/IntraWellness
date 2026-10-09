package com.intra.wellness.ui;

import android.os.Bundle;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.NavigationHelper;
import com.intra.wellness.utils.ProfileHelper;

public class MainNavigationActivity extends AppCompatActivity {
    public static final String EXTRA_START_TAB = "intra_start_tab";
    private static final String STATE_SELECTED_TAB = "selected_core_tab";
    private BottomNavigationView bottomNav;
    private View indicator;
    private View navContainer;
    private int selectedTab = NavigationHelper.TAB_SANCTUARY;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main_navigation);
        bottomNav = findViewById(R.id.bottomNavIntra);
        indicator = findViewById(R.id.navActiveIndicator);
        navContainer = findViewById(R.id.bottom_nav);
        ImageView profile = findViewById(R.id.ivHeaderProfileAvatar);
        ProfileHelper.loadAvatar(this, profile);
        if (profile != null) profile.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            startActivity(new android.content.Intent(this, ProfileDetailsActivity.class));
        });

        selectedTab = savedInstanceState == null
                ? getIntent().getIntExtra(EXTRA_START_TAB, NavigationHelper.TAB_SANCTUARY)
                : savedInstanceState.getInt(STATE_SELECTED_TAB, NavigationHelper.TAB_SANCTUARY);
        if (!isValidTab(selectedTab)) selectedTab = NavigationHelper.TAB_SANCTUARY;
        bottomNav.setItemActiveIndicatorEnabled(false);
        bottomNav.setSelectedItemId(menuId(selectedTab));
        bottomNav.post(this::shiftBottomNavIconsDownSlightly);
        bottomNav.setOnItemSelectedListener(item -> {
            int target = tabForMenuId(item.getItemId());
            HapticHelper.performTactileFeedback(bottomNav);
            if (!isValidTab(target)) return false;
            selectTab(target);
            return true;
        });

        if (savedInstanceState == null) {
            showTab(selectedTab, false);
        } else {
            Fragment restored = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
            int restoredTab = tabForFragment(restored);
            if (isValidTab(restoredTab)) selectedTab = restoredTab;
            bottomNav.setSelectedItemId(menuId(selectedTab));
        }
        navContainer.post(() -> positionIndicator(selectedTab, false));
    }

    public void selectTab(int targetTab) {
        if (!isValidTab(targetTab) || targetTab == selectedTab) return;
        int oldTab = selectedTab;
        selectedTab = targetTab;
        bottomNav.setSelectedItemId(menuId(targetTab));
        showTab(targetTab, true, oldTab);
        positionIndicator(targetTab, true);
    }

    private void showTab(int targetTab, boolean animate) {
        showTab(targetTab, animate, selectedTab);
    }

    private void showTab(int targetTab, boolean animate, int oldTab) {
        Fragment fragment = fragmentForTab(targetTab);
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (animate) {
            int enter = targetTab > oldTab ? R.anim.anim_slide_in_right : R.anim.anim_slide_in_left;
            int exit = targetTab > oldTab ? R.anim.anim_slide_out_left : R.anim.anim_slide_out_right;
            int popEnter = targetTab > oldTab ? R.anim.anim_slide_in_left : R.anim.anim_slide_in_right;
            int popExit = targetTab > oldTab ? R.anim.anim_slide_out_right : R.anim.anim_slide_out_left;
            transaction.setCustomAnimations(enter, exit, popEnter, popExit);
        }
        transaction.replace(R.id.fragment_container, fragment, tagForTab(targetTab)).commit();
    }

    private void positionIndicator(int tab, boolean animate) {
        if (navContainer == null || indicator == null || navContainer.getWidth() == 0) return;
        View menu = bottomNav.getChildCount() > 0 ? bottomNav.getChildAt(0) : null;
        if (!(menu instanceof android.view.ViewGroup) || ((android.view.ViewGroup) menu).getChildCount() <= tab) return;
        View item = ((android.view.ViewGroup) menu).getChildAt(tab);
        int[] itemLocation = new int[2];
        int[] containerLocation = new int[2];
        item.getLocationOnScreen(itemLocation);
        navContainer.getLocationOnScreen(containerLocation);
        float base = itemLocation[0] - containerLocation[0] + item.getWidth() / 2f - indicator.getWidth() / 2f;
        indicator.setVisibility(View.VISIBLE);
        if (!animate) {
            indicator.setTranslationX(base);
            return;
        }
        indicator.animate().translationX(base).setDuration(300L)
                .setInterpolator(new OvershootInterpolator(1.2f)).start();
    }

    private void shiftBottomNavIconsDownSlightly() {
        if (bottomNav.getChildCount() == 0
                || !(bottomNav.getChildAt(0) instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup menu = (android.view.ViewGroup) bottomNav.getChildAt(0);
        float offset = 2f * getResources().getDisplayMetrics().density;
        for (int i = 0; i < menu.getChildCount(); i++) {
            View item = menu.getChildAt(i);
            View icon = item.findViewById(com.google.android.material.R.id.navigation_bar_item_icon_view);
            if (icon != null) icon.setTranslationY(offset);
        }
    }

    @NonNull private Fragment fragmentForTab(int tab) {
        switch (tab) {
            case NavigationHelper.TAB_PRACTICES: return new PracticeFragment();
            case NavigationHelper.TAB_PATTERNS: return new PatternFragment();
            case NavigationHelper.TAB_MENTHRA: return new MenthraFragment();
            default: return new HomeFragment();
        }
    }

    private static int menuId(int tab) {
        switch (tab) {
            case NavigationHelper.TAB_PRACTICES: return R.id.nav_practices;
            case NavigationHelper.TAB_PATTERNS: return R.id.nav_patterns;
            case NavigationHelper.TAB_MENTHRA: return R.id.nav_menthra;
            default: return R.id.nav_sanctuary;
        }
    }

    private static int tabForMenuId(int id) {
        if (id == R.id.nav_sanctuary) return NavigationHelper.TAB_SANCTUARY;
        if (id == R.id.nav_practices) return NavigationHelper.TAB_PRACTICES;
        if (id == R.id.nav_patterns) return NavigationHelper.TAB_PATTERNS;
        if (id == R.id.nav_menthra) return NavigationHelper.TAB_MENTHRA;
        return -1;
    }

    private static boolean isValidTab(int tab) { return tab >= NavigationHelper.TAB_SANCTUARY && tab <= NavigationHelper.TAB_MENTHRA; }
    private static String tagForTab(int tab) { return "core-tab-" + tab; }

    private static int tabForFragment(@Nullable Fragment fragment) {
        if (fragment instanceof PracticeFragment) return NavigationHelper.TAB_PRACTICES;
        if (fragment instanceof PatternFragment) return NavigationHelper.TAB_PATTERNS;
        if (fragment instanceof MenthraFragment) return NavigationHelper.TAB_MENTHRA;
        if (fragment instanceof HomeFragment) return NavigationHelper.TAB_SANCTUARY;
        return -1;
    }

    @Override protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt(STATE_SELECTED_TAB, selectedTab);
        super.onSaveInstanceState(outState);
    }

    @Override public void onBackPressed() {
        if (selectedTab != NavigationHelper.TAB_SANCTUARY) selectTab(NavigationHelper.TAB_SANCTUARY);
        else super.onBackPressed();
    }
}
