package com.intra.wellness.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.utils.HapticHelper;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class OnboardingPrioritiesActivity extends AppCompatActivity {

    private final Set<String> selectedPractices = new HashSet<>();
    private ChipGroup chipGroupSomatic;
    private ChipGroup chipGroupReflection;
    private MaterialButton btnStep3Continue;
    private ImageButton btnBack;
    private AuthManager authManager;

    private String email = "";
    private int age = 28;
    private String gender = "Non-binary";
    private String motivation = "Better Sleep & Rest";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding_step3);

        authManager = new AuthManager(this);

        email = getIntent().getStringExtra("EXTRA_EMAIL");
        if (email == null || email.isEmpty()) email = authManager.getEmail();
        age = getIntent().getIntExtra("EXTRA_AGE", 28);
        gender = getIntent().getStringExtra("EXTRA_GENDER");
        if (gender == null) gender = "Non-binary";
        motivation = getIntent().getStringExtra("EXTRA_MOTIVATION");
        if (motivation == null) motivation = "Better Sleep & Rest";

        chipGroupSomatic = findViewById(R.id.chipGroupSomatic);
        chipGroupReflection = findViewById(R.id.chipGroupReflection);
        btnStep3Continue = findViewById(R.id.btnStep3Continue);
        btnBack = findViewById(R.id.btnBack);

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                finish();
            });
        }

        // Collect default selected chips
        collectSelectedChips();

        if (chipGroupSomatic != null) {
            chipGroupSomatic.setOnCheckedStateChangeListener((group, checkedIds) -> {
                HapticHelper.performTactileFeedback(group);
                collectSelectedChips();
            });
        }

        if (chipGroupReflection != null) {
            chipGroupReflection.setOnCheckedStateChangeListener((group, checkedIds) -> {
                HapticHelper.performTactileFeedback(group);
                collectSelectedChips();
            });
        }

        if (btnStep3Continue != null) {
            btnStep3Continue.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                syncProfileToSupabaseAndFinish();
            });
        }
    }

    private void collectSelectedChips() {
        selectedPractices.clear();
        if (chipGroupSomatic != null) {
            for (int id : chipGroupSomatic.getCheckedChipIds()) {
                Chip chip = findViewById(id);
                if (chip != null) selectedPractices.add(chip.getText().toString());
            }
        }
        if (chipGroupReflection != null) {
            for (int id : chipGroupReflection.getCheckedChipIds()) {
                Chip chip = findViewById(id);
                if (chip != null) selectedPractices.add(chip.getText().toString());
            }
        }
    }

    private void syncProfileToSupabaseAndFinish() {
        String userId = authManager.getUserId();
        if (userId == null) {
            navigateToDashboard();
            return;
        }

        // Fulfill complete user profile schema
        JsonObject profile = new JsonObject();
        profile.addProperty("id", userId);
        if (email != null && !email.isEmpty()) {
            profile.addProperty("email", email);
        }
        profile.addProperty("age", age);
        profile.addProperty("gender", gender);
        profile.addProperty("motivation", motivation);

        JsonArray prioritiesArray = new JsonArray();
        for (String p : selectedPractices) {
            prioritiesArray.add(p);
        }
        profile.add("priorities", prioritiesArray);

        SimpleDateFormat isoFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        isoFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        profile.addProperty("updated_at", isoFormat.format(new Date()));

        String token = authManager.getAccessToken() != null ? authManager.getAccessToken() : SupabaseConfig.SUPABASE_ANON_KEY;
        RequestBody body = RequestBody.create(profile.toString(), MediaType.parse("application/json; charset=utf-8"));

        Request request = new Request.Builder()
                .url(SupabaseConfig.REST_URL + "profiles")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + token)
                .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUiThread(() -> navigateToDashboard());
            }

            @Override
            public void onResponse(Call call, Response response) {
                runOnUiThread(() -> navigateToDashboard());
            }
        });
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(this, MainNavigationActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}
