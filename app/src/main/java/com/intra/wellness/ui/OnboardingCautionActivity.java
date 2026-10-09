package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageButton;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

/** Final onboarding wellbeing disclaimer. */
public class OnboardingCautionActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding_step4);

        ImageButton back = findViewById(R.id.btnBack);
        if (back != null) {
            back.setOnClickListener(view -> {
                HapticHelper.performTactileFeedback(view);
                finish();
            });
        }

        MaterialButton understand = findViewById(R.id.btnUnderstandCaution);
        understand.setOnClickListener(view -> {
            HapticHelper.performTactileFeedback(view);
            Intent home = new Intent(this, MainNavigationActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
            finish();
        });
    }
}
