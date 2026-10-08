package com.intra.wellness.ui;

import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.slider.Slider;
import com.google.gson.Gson;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.models.AiRecommendation;
import com.intra.wellness.models.CheckinPayload;
import com.intra.wellness.models.RemedyResponse;
import com.intra.wellness.music.IntraAudioPlayer;
import com.intra.wellness.music.Mood;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.utils.HapticHelper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class HabitEntryModalBottomSheet extends BottomSheetDialogFragment {

    public interface OnCheckinCompletedListener {
        void onRecommendationReceived(AiRecommendation recommendation);
    }

    private int mood = 8, anxiety = 3, energy = 7, focus = 8, appetite = 7, motivation = 6, stress = 4, creativity = 8, hydration = 6;
    private OnCheckinCompletedListener listener;
    private final Gson gson = new Gson();
    private AuthManager authManager;

    private Slider sliderMood, sliderAnxiety, sliderEnergy, sliderFocus, sliderAppetite, sliderMotivation, sliderStress, sliderCreativity;
    private TextView tvValMood, tvValAnxiety, tvValEnergy, tvValFocus, tvValAppetite, tvValMotivation, tvValStress, tvValCreativity, tvHydrationDisplay;
    private MaterialButton btnSaveCheckin;
    private ImageButton btnCloseCheckin;
    private TextView[] cups;

    public void setOnCheckinCompletedListener(OnCheckinCompletedListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.dialog_daily_checkin, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        authManager = new AuthManager(requireContext());
        initViews(view);
        setupSliders();
        setupHydration(view);

        if (btnCloseCheckin != null) {
            btnCloseCheckin.setOnClickListener(v -> dismiss());
        }

        if (btnSaveCheckin != null) {
            btnSaveCheckin.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                
                // Show analyzing state
                btnSaveCheckin.setEnabled(false);
                btnSaveCheckin.setText("Analyzing patterns...");

                int[] metricsArray = new int[]{mood, anxiety, energy, focus, appetite, motivation, stress, creativity, hydration};
                
                // Execute backend fetch
                fetchRemedyFromBackend(metricsArray);
            });
        }
    }

    private void fetchRemedyFromBackend(int[] metrics) {
        // 1. Convert the metrics array into a comma-separated string
        StringBuilder csvBuilder = new StringBuilder();
        for (int i = 0; i < metrics.length; i++) {
            csvBuilder.append(metrics[i]);
            if (i < metrics.length - 1) csvBuilder.append(",");
        }
        String csvDimensions = csvBuilder.toString();

        // Persist each submitted check-in immediately so chat/call suggestions use the latest entry,
        // even when the user closes the remedy popup without starting a practice.
        try {
            CheckinDatabaseHelper.getInstance(requireContext()).saveCheckin(
                    csvDimensions, "#10B981", "Daily check-in", "AI Remedy");
        } catch (Exception e) {
            Log.w("DailyCheckin", "Could not save local check-in", e);
        }

        // 2. Construct the strict JSON payload
        JSONObject jsonBody = new JSONObject();
        try {
            jsonBody.put("csv_dimensions", csvDimensions);
        } catch (JSONException e) {
            e.printStackTrace();
            return;
        }

        // 3. Create OkHttp RequestBody
        MediaType JSON = MediaType.parse("application/json; charset=utf-8");
        RequestBody body = RequestBody.create(jsonBody.toString(), JSON);

        // 4. Build the POST request
        Request request = new Request.Builder()
                .url("https://txihgtzhiovkkrqjziwf.supabase.co/functions/v1/ai-mood-recommender")
                .addHeader("Authorization", "Bearer " + SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        // 5. Execute asynchronously using our project client for consistency
        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                // Handle network failure
                e.printStackTrace();
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        btnSaveCheckin.setEnabled(true);
                        btnSaveCheckin.setText("Save Daily Check-in");
                        Toast.makeText(getContext(), "Connection failed", Toast.LENGTH_SHORT).show();
                    });
                }
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseData = response.body() != null ? response.body().string() : "Empty Body";

                if (response.isSuccessful()) {
                    RemedyResponse remedyResponse = gson.fromJson(responseData, RemedyResponse.class);
                    // Push UI update to the main thread
                    if (getActivity() != null) {
                        getActivity().runOnUiThread(() -> showRemedyDialog(remedyResponse));
                    }
                } else {
                    // Critical Debugging: Log the exact server rejection reason
                    Log.e("EdgeFunctionError", "HTTP Code: " + response.code() + " | Server Response: " + responseData);
                    if (getActivity() != null) {
                        getActivity().runOnUiThread(() -> {
                            btnSaveCheckin.setEnabled(true);
                            btnSaveCheckin.setText("Save Daily Check-in");
                            Toast.makeText(getContext(), "AI Sync Error " + response.code(), Toast.LENGTH_SHORT).show();
                        });
                    }
                }
            }
        });
    }

    private void showRemedyDialog(RemedyResponse response) {
        if (getActivity() == null) return;
        
        Dialog dialog = new Dialog(getActivity());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_remedy_popup);
        
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvIssue = dialog.findViewById(R.id.tv_identified_issue);
        TextView tvRemedy = dialog.findViewById(R.id.tv_remedy);
        LinearLayout actionsContainer = dialog.findViewById(R.id.ll_practice_actions);
        MaterialButton btnHealingMusic = dialog.findViewById(R.id.btn_play_healing_music);

        if (tvIssue != null) tvIssue.setText(response.getIdentifiedIssue());
        if (tvRemedy != null) tvRemedy.setText(response.getRemedy());

        String suggestedVideoId = extractYouTubeVideoId(response.getYoutubeSongUrl());
        if (btnHealingMusic != null && suggestedVideoId != null) {
            btnHealingMusic.setVisibility(View.VISIBLE);
            btnHealingMusic.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                Intent intent = new Intent(requireContext(), MusicPlayerActivity.class);
                intent.putExtra(MusicPlayerActivity.EXTRA_INITIAL_VIDEO_ID, suggestedVideoId);
                startActivity(intent);
                dialog.dismiss();
                dismiss();
            });
        }

        if (actionsContainer != null) {
            List<RemedyResponse.PracticeAction> actions = new ArrayList<>(response.getPractices());
            if (actions.isEmpty() && response.getPracticeType() != null) {
                actions.add(new RemedyResponse.PracticeAction(1, "Start suggested practice",
                        response.getIdentifiedIssue(), response.getRemedy(), response.getPracticeType()));
            }
            if (actions.isEmpty()) {
                actions.add(new RemedyResponse.PracticeAction(1, "Mood reflection",
                        response.getIdentifiedIssue(), response.getRemedy(), "MOOD_REFLECT"));
            }
            actions.sort(Comparator.comparingInt(RemedyResponse.PracticeAction::getPriority));

            for (RemedyResponse.PracticeAction action : actions) {
                View actionRow = LayoutInflater.from(requireContext())
                        .inflate(R.layout.item_remedy_practice_button, actionsContainer, false);
                MaterialButton actionButton = actionRow.findViewById(R.id.btn_start_practice_action);
                String title = action.getTitle() == null || action.getTitle().trim().isEmpty()
                        ? "Start suggested practice" : action.getTitle();
                actionButton.setText(action.getPriority() + "  ·  " + title);
                actionButton.setOnClickListener(v -> {
                    HapticHelper.performTactileFeedback(v);
                    dialog.dismiss();
                    if (response.getColorState() != null) {
                        IntraAudioPlayer.getInstance().playMood(Mood.fromString(response.getColorState()));
                    }
                    saveFinalDataSilently(mood + "," + anxiety + "," + energy + "," + focus + "," + appetite + "," + motivation + "," + stress + "," + creativity + "," + hydration, response);
                    routeToPractice(action.getPracticeType());
                    dismiss();
                });
                actionsContainer.addView(actionRow);
            }
        }
        dialog.show();
    }

    @Nullable
    private String extractYouTubeVideoId(@Nullable String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return null;
        try {
            Uri uri = Uri.parse(rawUrl.trim());
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null) return null;
            host = host.toLowerCase(java.util.Locale.ROOT);
            String videoId = null;
            if ("youtu.be".equals(host)) {
                videoId = uri.getLastPathSegment();
            } else if ("youtube.com".equals(host) || "www.youtube.com".equals(host)
                    || "m.youtube.com".equals(host) || "music.youtube.com".equals(host)) {
                videoId = uri.getQueryParameter("v");
                if (videoId == null) {
                    List<String> segments = uri.getPathSegments();
                    if (segments.size() >= 2 && ("embed".equals(segments.get(0)) || "shorts".equals(segments.get(0)))) {
                        videoId = segments.get(1);
                    }
                }
            }
            return videoId != null && videoId.matches("[A-Za-z0-9_-]{11}") ? videoId : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void routeToPractice(String practiceType) {
        Class<?> destination;
        if ("ANXIETY_BREATHE".equals(practiceType) || "STRESS_GROUNDING".equals(practiceType)) {
            destination = BreathingPracticeActivity.class;
        } else if ("HYDRATION_RITUAL".equals(practiceType)) {
            destination = HydrationRitualActivity.class;
        } else if ("FOCUS_TIMER".equals(practiceType) || "ENERGY_BOOST".equals(practiceType)) {
            destination = FocusTimerActivity.class;
        } else {
            destination = GeneralVibeHubActivity.class;
            practiceType = "MOOD_REFLECT";
        }

        Intent intent = new Intent(requireContext(), destination);
        intent.putExtra("practice_type", practiceType);
        startActivity(intent);
    }

    private void saveFinalDataSilently(String csv, RemedyResponse response) {
        String userId = authManager.getUserId() != null ? authManager.getUserId() : "user_" + System.currentTimeMillis();
        String color = (response != null && response.getColorState() != null) ? "#2E8B57" : "#10B981";
        String issue = (response != null) ? response.getIdentifiedIssue() : "Daily Check-in";

        try { CheckinDatabaseHelper.getInstance(requireContext()).saveCheckin(csv, color, issue, "AI Remedy"); } catch (Exception ignored) {}
        
        CheckinPayload payload = new CheckinPayload(userId, csv, "AI Remedy Sync", color, issue, "AI Remedy");
        RequestBody body = RequestBody.create(gson.toJson(payload), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(SupabaseConfig.REST_URL + "daily_checkins")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + (authManager.getAccessToken() != null ? authManager.getAccessToken() : SupabaseConfig.SUPABASE_ANON_KEY))
                .post(body).build();
        
        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {}
            @Override public void onResponse(@NonNull Call call, @NonNull Response response) {}
        });
    }

    private void initViews(View view) {
        sliderMood = view.findViewById(R.id.sliderMood);
        sliderAnxiety = view.findViewById(R.id.sliderAnxiety);
        sliderEnergy = view.findViewById(R.id.sliderEnergy);
        sliderFocus = view.findViewById(R.id.sliderFocus);
        sliderAppetite = view.findViewById(R.id.sliderAppetite);
        sliderMotivation = view.findViewById(R.id.sliderMotivation);
        sliderStress = view.findViewById(R.id.sliderStress);
        sliderCreativity = view.findViewById(R.id.sliderCreativity);
        tvValMood = view.findViewById(R.id.tvValMood);
        tvValAnxiety = view.findViewById(R.id.tvValAnxiety);
        tvValEnergy = view.findViewById(R.id.tvValEnergy);
        tvValFocus = view.findViewById(R.id.tvValFocus);
        tvValAppetite = view.findViewById(R.id.tvValAppetite);
        tvValMotivation = view.findViewById(R.id.tvValMotivation);
        tvValStress = view.findViewById(R.id.tvValStress);
        tvValCreativity = view.findViewById(R.id.tvValCreativity);
        tvHydrationDisplay = view.findViewById(R.id.tvHydrationDisplay);
        btnSaveCheckin = view.findViewById(R.id.btnSaveCheckin);
        btnCloseCheckin = view.findViewById(R.id.btnCloseCheckin);
    }

    private void setupSliders() {
        bindIntSlider(sliderMood, tvValMood, val -> mood = val);
        bindIntSlider(sliderAnxiety, tvValAnxiety, val -> anxiety = val);
        bindIntSlider(sliderEnergy, tvValEnergy, val -> energy = val);
        bindIntSlider(sliderFocus, tvValFocus, val -> focus = val);
        bindIntSlider(sliderAppetite, tvValAppetite, val -> appetite = val);
        bindIntSlider(sliderMotivation, tvValMotivation, val -> motivation = val);
        bindIntSlider(sliderStress, tvValStress, val -> stress = val);
        bindIntSlider(sliderCreativity, tvValCreativity, val -> creativity = val);
    }

    private void bindIntSlider(Slider slider, TextView tv, OnIntValueChange callback) {
        if (slider == null) return;
        slider.setStepSize(1.0f);
        slider.addOnChangeListener((s, value, fromUser) -> {
            int intVal = Math.round(value);
            if (tv != null) tv.setText(intVal + " / 10");
            callback.onChange(intVal);
        });
    }

    private interface OnIntValueChange { void onChange(int value); }

    private void setupHydration(View view) {
        cups = new TextView[]{view.findViewById(R.id.cup1), view.findViewById(R.id.cup2), view.findViewById(R.id.cup3), view.findViewById(R.id.cup4), view.findViewById(R.id.cup5), view.findViewById(R.id.cup6), view.findViewById(R.id.cup7), view.findViewById(R.id.cup8)};
        updateHydrationUI();
        for (int i = 0; i < cups.length; i++) {
            final int index = i + 1;
            if (cups[i] != null) {
                cups[i].setOnClickListener(v -> {
                    HapticHelper.performTactileFeedback(v);
                    hydration = index;
                    updateHydrationUI();
                });
            }
        }
    }

    private void updateHydrationUI() {
        if (tvHydrationDisplay != null) tvHydrationDisplay.setText(hydration + " / 8 cups");
        for (int i = 0; i < cups.length; i++) if (cups[i] != null) cups[i].setText(i < hydration ? "💧" : "⚪");
    }
}
