package com.intra.wellness;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;

public class IntraApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Enable VectorDrawable compatibility across all Android OS versions
        AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);
        com.intra.wellness.auth.ClerkAuthBridge.initialize(this);
        com.intra.wellness.alarm.HydrationReminderScheduler.schedule(this);
    }
}
