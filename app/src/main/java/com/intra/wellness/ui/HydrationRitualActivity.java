package com.intra.wellness.ui;

import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

public class HydrationRitualActivity extends AppCompatActivity {
    private static final int GLASS_GOAL = 5;
    private int glassesLogged;
    private WaterGlassView waterGlass;
    private TextView countLabel, promptLabel;
    private MaterialButton logButton;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice_hydration);
        waterGlass = findViewById(R.id.viewWaterGlass);
        countLabel = findViewById(R.id.tvHydrationCount);
        promptLabel = findViewById(R.id.tvHydrationPrompt);
        logButton = findViewById(R.id.btnLogGlass);

        ImageButton close = findViewById(R.id.btnClosePractice);
        close.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); finish(); });
        logButton.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            if (glassesLogged < GLASS_GOAL) glassesLogged++;
            waterGlass.animateFillTo(glassesLogged / (float) GLASS_GOAL);
            countLabel.setText(glassesLogged + " of " + GLASS_GOAL + " glasses logged");
            if (glassesLogged == GLASS_GOAL) {
                promptLabel.setText("A lovely pause. Keep sipping at your own pace.");
                logButton.setText("Ritual complete");
                logButton.setEnabled(false);
            }
        });
    }
}
