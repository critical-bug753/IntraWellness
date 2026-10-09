package com.intra.wellness.utils;

import android.app.Activity;
import android.content.Intent;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.PathInterpolator;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.intra.wellness.R;

public class NavigationHelper {

    public static final int TAB_SANCTUARY = 0;
    public static final int TAB_PRACTICES = 1;
    public static final int TAB_PATTERNS = 2;
    public static final int TAB_MENTHRA = 3;
    private static final String EXTRA_PREVIOUS_TAB = "intra_previous_tab";

    public static void navigateTab(Activity currentActivity, Class<?> targetClass, int currentTabIndex, int targetTabIndex) {
        if (currentActivity == null || targetClass == null || currentTabIndex == targetTabIndex) return;

        Intent intent = new Intent(currentActivity, targetClass);
        intent.putExtra(EXTRA_PREVIOUS_TAB, currentTabIndex);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        currentActivity.startActivity(intent);

        if (targetTabIndex > currentTabIndex) {
            // Forward/Right in tabs: Slide from Right to Left
            currentActivity.overridePendingTransition(R.anim.anim_slide_in_right, R.anim.anim_slide_out_left);
        } else {
            // Backward/Left in tabs: Slide from Left to Right
            currentActivity.overridePendingTransition(R.anim.anim_slide_in_left, R.anim.anim_slide_out_right);
        }
        currentActivity.finish();
    }

    /** Selects the current tab and slides the shared active pill from the last tab. */
    public static void initializeBottomNavigation(Activity activity, BottomNavigationView nav, int selectedTab) {
        if (activity == null || nav == null) return;
        nav.setItemActiveIndicatorEnabled(false);
        int previousTab = activity.getIntent().getIntExtra(EXTRA_PREVIOUS_TAB, selectedTab);
        if (previousTab < TAB_SANCTUARY || previousTab > TAB_MENTHRA) previousTab = selectedTab;
        nav.setSelectedItemId(menuIdForTab(previousTab));
        final int fromTab = previousTab;
        View container = activity.findViewById(R.id.bottom_nav);
        if (container == null) {
            nav.setSelectedItemId(menuIdForTab(selectedTab));
            return;
        }
        View.OnLayoutChangeListener[] listener = new View.OnLayoutChangeListener[1];
        listener[0] = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right <= left) return;
            view.removeOnLayoutChangeListener(listener[0]);
            animateIndicator(activity, nav, view, fromTab, selectedTab);
        };
        container.addOnLayoutChangeListener(listener[0]);
        if (container.getWidth() > 0) {
            container.removeOnLayoutChangeListener(listener[0]);
            animateIndicator(activity, nav, container, fromTab, selectedTab);
        }
    }

    private static void animateIndicator(Activity activity, BottomNavigationView nav, View container,
                                         int fromTab, int selectedTab) {
        View indicator = activity.findViewById(R.id.navActiveIndicator);
        if (indicator == null || container.getWidth() == 0) {
            nav.setSelectedItemId(menuIdForTab(selectedTab));
            return;
        }
        float fromX = indicatorOffset(container, indicator, fromTab);
        float toX = indicatorOffset(container, indicator, selectedTab);
        indicator.setTranslationX(fromX);
        indicator.setVisibility(View.VISIBLE);
        nav.setSelectedItemId(menuIdForTab(selectedTab));
        if (fromTab == selectedTab) {
            indicator.setTranslationX(toX);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(fromX, toX);
        animator.setDuration(360L);
        animator.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        animator.addUpdateListener(value -> indicator.setTranslationX((float) value.getAnimatedValue()));
        animator.start();
    }

    private static int menuIdForTab(int tab) {
        switch (tab) {
            case TAB_PRACTICES: return R.id.nav_practices;
            case TAB_PATTERNS: return R.id.nav_patterns;
            case TAB_MENTHRA: return R.id.nav_menthra;
            default: return R.id.nav_sanctuary;
        }
    }

    private static float indicatorOffset(View container, View indicator, int tab) {
        float center = container.getWidth() * ((tab + 0.5f) / 4f);
        if (container.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            center = container.getWidth() - center;
            return center - indicator.getWidth() / 2f - (container.getWidth() - indicator.getWidth());
        }
        return center - indicator.getWidth() / 2f;
    }

    public static void openBottomUp(Activity currentActivity, Intent intent) {
        if (currentActivity == null || intent == null) return;
        currentActivity.startActivity(intent);
        currentActivity.overridePendingTransition(R.anim.anim_slide_in_bottom, R.anim.anim_slide_out_top);
    }

    public static void finishBottomUp(Activity currentActivity) {
        if (currentActivity == null) return;
        currentActivity.finish();
        currentActivity.overridePendingTransition(R.anim.anim_slide_in_top, R.anim.anim_slide_out_bottom);
    }

    /** Handles a horizontal swipe across the four primary tabs. */
    public static boolean handleTabSwipe(Activity activity, android.view.MotionEvent event, int currentIndex) {
        if (activity == null || event == null) return false;
        final int action = event.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            activity.getWindow().getDecorView().setTag(R.id.tag_nav_swipe_x, event.getX());
            activity.getWindow().getDecorView().setTag(R.id.tag_nav_swipe_y, event.getY());
            return false;
        }
        if (action != android.view.MotionEvent.ACTION_UP) return false;
        android.view.View decor = activity.getWindow().getDecorView();
        Object startXValue = decor.getTag(R.id.tag_nav_swipe_x);
        Object startYValue = decor.getTag(R.id.tag_nav_swipe_y);
        decor.setTag(R.id.tag_nav_swipe_x, null);
        decor.setTag(R.id.tag_nav_swipe_y, null);
        if (!(startXValue instanceof Float) || !(startYValue instanceof Float)) return false;
        float startX = (Float) startXValue;
        float startY = (Float) startYValue;
        float dx = event.getX() - startX;
        float dy = event.getY() - startY;
        float threshold = 72 * activity.getResources().getDisplayMetrics().density;
        if (Math.abs(dx) < threshold || Math.abs(dx) <= Math.abs(dy) * 1.25f) return false;

        android.view.View focused = activity.getCurrentFocus();
        if (focused instanceof android.widget.EditText) return false;
        android.view.View nav = activity.findViewById(R.id.bottomNavIntra);
        if (nav != null) {
            android.graphics.Rect bounds = new android.graphics.Rect();
            nav.getGlobalVisibleRect(bounds);
            int[] location = new int[2];
            decor.getLocationOnScreen(location);
            if (bounds.contains(Math.round(startX + location[0]), Math.round(startY + location[1]))) return false;
        }
        int targetIndex = dx < 0 ? currentIndex + 1 : currentIndex - 1;
        if (targetIndex < TAB_SANCTUARY || targetIndex > TAB_MENTHRA) return false;
        Class<?> destination = targetIndex == TAB_SANCTUARY ? com.intra.wellness.ui.HomeDashboardActivity.class
                : targetIndex == TAB_PRACTICES ? com.intra.wellness.ui.SmallThingsDirectoryActivity.class
                : targetIndex == TAB_PATTERNS ? com.intra.wellness.ui.MyPatternsActivity.class
                : com.intra.wellness.ui.ChatbotActivity.class;
        navigateTab(activity, destination, currentIndex, targetIndex);
        return true;
    }
}
