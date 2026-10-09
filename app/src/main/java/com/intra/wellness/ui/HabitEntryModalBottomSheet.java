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
import android.util.Base64;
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
import com.intra.wellness.auth.ClerkAuthBridge;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.models.AiRecommendation;
import com.intra.wellness.models.RemedyResponse;
import com.intra.wellness.music.IntraAudioPlayer;
import com.intra.wellness.music.Mood;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.utils.HapticHelper;

import org.json.JSONException;
import org.json.JSONArray;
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

    private int happiness = 8, anxietyTension = 3, physicalEnergy = 7, focusClarity = 8, foodNutrition = 7, sleep = 4, hydration = 6;
    private OnCheckinCompletedListener listener;
    private final Gson gson = new Gson();
    private AuthManager authManager;

    private Slider sliderHappiness, sliderAnxietyTension, sliderPhysicalEnergy, sliderFocusClarity, sliderFoodNutrition, sliderSleep, sliderHydration;
    private TextView tvValHappiness, tvValAnxietyTension, tvValPhysicalEnergy, tvValFocusClarity, tvValFoodNutrition, tvValSleep, tvValHydration;
    private MaterialButton btnSaveCheckin;
    private ImageButton btnCloseCheckin;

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

        if (btnCloseCheckin != null) {
            btnCloseCheckin.setOnClickListener(v -> dismiss());
        }

        if (btnSaveCheckin != null) {
            btnSaveCheckin.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                
                // Show analyzing state
                btnSaveCheckin.setEnabled(false);
                btnSaveCheckin.setText("Analyzing patterns...");

                int[] metricsArray = new int[]{happiness, anxietyTension, physicalEnergy, focusClarity, foodNutrition, sleep, hydration};
                
                // Execute backend fetch
                fetchRemedyFromBackend(metricsArray);
            });
        }
    }

    private void fetchRemedyFromBackend(int[] metrics) {
        if (!isAdded() || authManager == null) return;
        ClerkAuthBridge.refreshSupabaseToken(requireActivity(), new ClerkAuthBridge.TokenCallback() {
            @Override public void onTokenReady(String token) {
                if (!isAdded()) return;
                if (!authManager.updateAccessToken(token)) {
                    resetSaveButton("Your session expired. Please sign in again.");
                    return;
                }
                fetchRemedyWithToken(metrics, token);
            }

            @Override public void onFailure(String message) {
                if (isAdded()) resetSaveButton("Could not refresh your session. Please sign in again.");
                Log.w("DailyCheckin", "Clerk session token refresh failed: " + message);
            }
        });
    }

    private void resetSaveButton(String message) {
        if (btnSaveCheckin != null) {
            btnSaveCheckin.setEnabled(true);
            btnSaveCheckin.setText("Save my check-in");
        }
        if (isAdded()) Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
    }

    private void fetchRemedyWithToken(int[] metrics, String token) {
        // 1. Convert the metrics array into a comma-separated string
        StringBuilder csvBuilder = new StringBuilder();
        for (int i = 0; i < metrics.length; i++) {
            csvBuilder.append(metrics[i]);
            if (i < metrics.length - 1) csvBuilder.append(",");
        }
        String csvDimensions = csvBuilder.toString();
        String userId = getTokenSubject(token);
        if (userId == null || userId.trim().isEmpty()) {
            btnSaveCheckin.setEnabled(true);
            btnSaveCheckin.setText("Save my check-in");
            Toast.makeText(getContext(), "Your session has expired. Please sign in again.", Toast.LENGTH_SHORT).show();
            return;
        }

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
            String[] metricNames = {"happiness", "anxiety_tension", "physical_energy", "focus_clarity", "food_nutrition", "sleep", "hydration"};
            JSONArray dimensions = new JSONArray();
            JSONArray dimensionNames = new JSONArray();
            for (int i = 0; i < metrics.length; i++) {
                dimensions.put(metrics[i]);
                dimensionNames.put(metricNames[i]);
            }
            jsonBody.put("user_id", userId);
            jsonBody.put("dimensions", dimensions);
            jsonBody.put("dimension_names", dimensionNames);
            jsonBody.put("csv_dimensions", csvDimensions);
            jsonBody.put("reflection_text", "Daily check-in");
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
                .addHeader("Authorization", "Bearer " + token)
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
                        btnSaveCheckin.setText("Save my check-in");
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
                        getActivity().runOnUiThread(() -> {
                            saveLocalCheckinAnalysis(csvDimensions, remedyResponse);
                            showRemedyDialog(remedyResponse);
                        });
                    }
                } else {
                    // Critical Debugging: Log the exact server rejection reason
                    Log.e("EdgeFunctionError", "HTTP Code: " + response.code() + " | Server Response: " + responseData);
                    if (getActivity() != null) {
                        getActivity().runOnUiThread(() -> {
                            btnSaveCheckin.setEnabled(true);
                            btnSaveCheckin.setText("Save my check-in");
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
        if ("BREATHING".equals(practiceType) || "ANXIETY_BREATHE".equals(practiceType) || "STRESS_GROUNDING".equals(practiceType)) {
            destination = BreathingPracticeActivity.class;
        } else if ("MEDITATION".equals(practiceType) || "FOCUS_TIMER".equals(practiceType) || "ENERGY_BOOST".equals(practiceType)) {
            destination = FocusTimerActivity.class;
        } else if ("WALKING".equals(practiceType)) {
            destination = SomaticWalkActivity.class;
        } else if ("MIRA_CALL".equals(practiceType)) {
            destination = VoiceCallActivity.class;
        } else if ("MENTHRA_CHAT".equals(practiceType)) {
            destination = ChatbotActivity.class;
        } else if ("ALARM".equals(practiceType)) {
            destination = AlarmActivity.class;
        } else {
            destination = ChatbotActivity.class;
            practiceType = "MENTHRA_CHAT";
        }

        Intent intent = new Intent(requireContext(), destination);
        intent.putExtra("practice_type", practiceType);
        startActivity(intent);
    }

    private void saveLocalCheckinAnalysis(String csv, RemedyResponse response) {
        String color = colorForState(response != null ? response.getColorState() : null);
        String issue = (response != null) ? response.getIdentifiedIssue() : "Daily Check-in";
        try { CheckinDatabaseHelper.getInstance(requireContext()).saveCheckin(csv, color, issue, "AI Remedy"); } catch (Exception ignored) {}
    }

    /** Uses the identity carried by the Supabase-compatible session token for RLS ownership. */
    @Nullable
    private String getTokenSubject(@Nullable String token) {
        if (token == null) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null; // Reject the anon key and malformed tokens.
        try {
            byte[] payload = Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            JSONObject claims = new JSONObject(new String(payload, java.nio.charset.StandardCharsets.UTF_8));
            String subject = claims.optString("sub", "").trim();
            return subject.isEmpty() ? null : subject;
        } catch (Exception e) {
            Log.w("DailyCheckin", "Could not read authenticated user from session token", e);
            return null;
        }
    }

    private void initViews(View view) {
        sliderHappiness = view.findViewById(R.id.sliderHappiness);
        sliderAnxietyTension = view.findViewById(R.id.sliderAnxietyTension);
        sliderPhysicalEnergy = view.findViewById(R.id.sliderPhysicalEnergy);
        sliderFocusClarity = view.findViewById(R.id.sliderFocusClarity);
        sliderFoodNutrition = view.findViewById(R.id.sliderFoodNutrition);
        sliderSleep = view.findViewById(R.id.sliderSleep);
        sliderHydration = view.findViewById(R.id.sliderHydration);
        tvValHappiness = view.findViewById(R.id.tvValHappiness);
        tvValAnxietyTension = view.findViewById(R.id.tvValAnxietyTension);
        tvValPhysicalEnergy = view.findViewById(R.id.tvValPhysicalEnergy);
        tvValFocusClarity = view.findViewById(R.id.tvValFocusClarity);
        tvValFoodNutrition = view.findViewById(R.id.tvValFoodNutrition);
        tvValSleep = view.findViewById(R.id.tvValSleep);
        tvValHydration = view.findViewById(R.id.tvValHydration);
        btnSaveCheckin = view.findViewById(R.id.btnSaveCheckin);
        if (btnSaveCheckin != null) btnSaveCheckin.setText("Save my check-in");
        btnCloseCheckin = view.findViewById(R.id.btnCloseCheckin);
    }

    private String colorForState(String state) {
        if (state == null) return "#10B981";
        switch (state.toLowerCase(java.util.Locale.US)) {
            case "flourishing": return "#10B981";
            case "calm": return "#06B6D4";
            case "steady": return "#2563EB";
            case "tender": return "#F97316";
            case "sleepy": return "#8B5CF6";
            default: return "#10B981";
        }
    }

    private void setupSliders() {
        bindIntSlider(sliderHappiness, tvValHappiness, val -> happiness = val);
        bindIntSlider(sliderAnxietyTension, tvValAnxietyTension, val -> anxietyTension = val);
        bindIntSlider(sliderPhysicalEnergy, tvValPhysicalEnergy, val -> physicalEnergy = val);
        bindIntSlider(sliderFocusClarity, tvValFocusClarity, val -> focusClarity = val);
        bindIntSlider(sliderFoodNutrition, tvValFoodNutrition, val -> foodNutrition = val);
        bindIntSlider(sliderSleep, tvValSleep, val -> sleep = val);
        bindIntSlider(sliderHydration, tvValHydration, val -> hydration = val);
    }

    private void bindIntSlider(Slider slider, TextView tv, OnIntValueChange callback) {
        if (slider == null) return;
        slider.setStepSize(1.0f);
        final int[] lastHapticValue = {Math.round(slider.getValue())};
        slider.addOnChangeListener((s, value, fromUser) -> {
            int intVal = Math.round(value);
            if (tv != null) tv.setText(intVal + " / 10");
            if (fromUser && intVal != lastHapticValue[0]) HapticHelper.performSubtleFeedback(s);
            lastHapticValue[0] = intVal;
            callback.onChange(intVal);
        });
    }

    private interface OnIntValueChange { void onChange(int value); }

}
