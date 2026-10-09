package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

public class OnboardingAgeGenderActivity extends AppCompatActivity {

    private int age = 28;
    private String selectedGender = "Non-binary";
    private String email = "";

    private TextView tvAgeDisplay;
    private MaterialButton btnMinusAge;
    private MaterialButton btnPlusAge;
    private ChipGroup chipGroupGender;
    private MaterialButton btnStep1Continue;
    private ImageButton btnBack;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding_step1);

        email = getIntent().getStringExtra("EXTRA_EMAIL");

        tvAgeDisplay = findViewById(R.id.tvAgeDisplay);
        btnMinusAge = findViewById(R.id.btnMinusAge);
        btnPlusAge = findViewById(R.id.btnPlusAge);
        chipGroupGender = findViewById(R.id.chipGroupGender);
        btnStep1Continue = findViewById(R.id.btnStep1Continue);
        btnBack = findViewById(R.id.btnBack);

        updateAgeDisplay(false);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                finish();
            });
        }

        if (btnMinusAge != null) {
            btnMinusAge.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                if (age > 13) {
                    age--;
                    updateAgeDisplay(true);
                }
            });
        }

        if (btnPlusAge != null) {
            btnPlusAge.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                if (age < 100) {
                    age++;
                    updateAgeDisplay(true);
                }
            });
        }

        if (chipGroupGender != null) {
            chipGroupGender.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (!checkedIds.isEmpty()) {
                    Chip selectedChip = findViewById(checkedIds.get(0));
                    if (selectedChip != null) {
                        HapticHelper.performTactileFeedback(selectedChip);
                        selectedGender = selectedChip.getText().toString();
                    }
                }
            });
        }

        if (btnStep1Continue != null) {
            btnStep1Continue.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                getSharedPreferences("intra_profile_demographics", MODE_PRIVATE).edit()
                        .putInt("age_at_registration", age)
                        .putInt("age_registration_year", java.util.Calendar.getInstance().get(java.util.Calendar.YEAR))
                        .putString("gender", selectedGender)
                        .apply();
                Intent intent = new Intent(this, OnboardingMotivationActivity.class);
                intent.putExtra("EXTRA_EMAIL", email);
                intent.putExtra("EXTRA_AGE", age);
                intent.putExtra("EXTRA_GENDER", selectedGender);
                startActivity(intent);
            });
        }
    }

    private void updateAgeDisplay(boolean animate) {
        if (tvAgeDisplay != null) {
            tvAgeDisplay.setText(age + " years");
            if (animate) {
                tvAgeDisplay.animate().scaleX(1.15f).scaleY(1.15f).setDuration(80)
                        .withEndAction(() -> tvAgeDisplay.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start())
                        .start();
            }
        }
    }
}
