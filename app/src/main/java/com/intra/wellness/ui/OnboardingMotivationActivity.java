package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

public class OnboardingMotivationActivity extends AppCompatActivity {

    private String selectedMotivation = "Better Sleep & Rest";
    private String email = "";
    private int age = 28;
    private String gender = "Non-binary";

    private MaterialCardView cardCalmAnxiety;
    private MaterialCardView cardBetterSleep;
    private MaterialCardView cardFocusClarity;
    private MaterialCardView cardEmotionalHealing;

    private ImageView ivCheckAnxiety;
    private ImageView ivCheckSleep;
    private ImageView ivCheckFocus;
    private ImageView ivCheckHealing;

    private MaterialButton btnStep2Continue;
    private ImageButton btnBack;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding_step2);

        email = getIntent().getStringExtra("EXTRA_EMAIL");
        age = getIntent().getIntExtra("EXTRA_AGE", 28);
        gender = getIntent().getStringExtra("EXTRA_GENDER");
        if (gender == null) gender = "Non-binary";

        cardCalmAnxiety = findViewById(R.id.cardCalmAnxiety);
        cardBetterSleep = findViewById(R.id.cardBetterSleep);
        cardFocusClarity = findViewById(R.id.cardFocusClarity);
        cardEmotionalHealing = findViewById(R.id.cardEmotionalHealing);

        ivCheckAnxiety = findViewById(R.id.ivCheckAnxiety);
        ivCheckSleep = findViewById(R.id.ivCheckSleep);
        ivCheckFocus = findViewById(R.id.ivCheckFocus);
        ivCheckHealing = findViewById(R.id.ivCheckHealing);

        btnStep2Continue = findViewById(R.id.btnStep2Continue);
        btnBack = findViewById(R.id.btnBack);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                finish();
            });
        }

        if (cardCalmAnxiety != null) {
            cardCalmAnxiety.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                selectMotivation("Calm Anxiety & Overwhelm", cardCalmAnxiety, ivCheckAnxiety);
            });
        }

        if (cardBetterSleep != null) {
            cardBetterSleep.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                selectMotivation("Better Sleep & Rest", cardBetterSleep, ivCheckSleep);
            });
        }

        if (cardFocusClarity != null) {
            cardFocusClarity.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                selectMotivation("Mindful Focus & Clarity", cardFocusClarity, ivCheckFocus);
            });
        }

        if (cardEmotionalHealing != null) {
            cardEmotionalHealing.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                selectMotivation("Emotional Healing & Compassion", cardEmotionalHealing, ivCheckHealing);
            });
        }

        if (btnStep2Continue != null) {
            btnStep2Continue.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                Intent intent = new Intent(this, OnboardingPrioritiesActivity.class);
                intent.putExtra("EXTRA_EMAIL", email);
                intent.putExtra("EXTRA_AGE", age);
                intent.putExtra("EXTRA_GENDER", gender);
                intent.putExtra("EXTRA_MOTIVATION", selectedMotivation);
                startActivity(intent);
            });
        }
    }

    private void selectMotivation(String motivation, MaterialCardView selectedCard, ImageView selectedCheck) {
        selectedMotivation = motivation;

        // Reset all cards
        resetCard(cardCalmAnxiety, ivCheckAnxiety);
        resetCard(cardBetterSleep, ivCheckSleep);
        resetCard(cardFocusClarity, ivCheckFocus);
        resetCard(cardEmotionalHealing, ivCheckHealing);

        // Highlight selected card
        if (selectedCard != null) {
            selectedCard.setStrokeColor(getColor(R.color.intra_primary));
            selectedCard.setStrokeWidth(Math.round(2 * getResources().getDisplayMetrics().density));
            selectedCard.setCardBackgroundColor(getColor(R.color.intra_cyan_light));
        }
        if (selectedCheck != null) {
            selectedCheck.setVisibility(View.VISIBLE);
        }
    }

    private void resetCard(MaterialCardView card, ImageView check) {
        if (card != null) {
            card.setStrokeColor(getColor(R.color.intra_stroke_subtle));
            card.setStrokeWidth(Math.round(1 * getResources().getDisplayMetrics().density));
            card.setCardBackgroundColor(getColor(R.color.intra_card_bg));
        }
        if (check != null) {
            check.setVisibility(View.GONE);
        }
    }
}
