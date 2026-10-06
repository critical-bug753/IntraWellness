package com.intra.wellness.utils;

import android.app.Activity;
import android.content.Intent;
import com.intra.wellness.R;

public class NavigationHelper {

    public static final int TAB_SANCTUARY = 0;
    public static final int TAB_PRACTICES = 1;
    public static final int TAB_PATTERNS = 2;
    public static final int TAB_PROFILE = 3;

    public static void navigateTab(Activity currentActivity, Class<?> targetClass, int currentTabIndex, int targetTabIndex) {
        if (currentActivity == null || targetClass == null || currentTabIndex == targetTabIndex) return;

        Intent intent = new Intent(currentActivity, targetClass);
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
}
