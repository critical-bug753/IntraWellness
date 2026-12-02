package com.intra.wellness.ui;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.intra.wellness.R;
import com.intra.wellness.auth.ClerkAuthBridge;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.models.ChatGuideResponse;
import com.intra.wellness.models.ChatMessage;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.utils.HapticHelper;
import com.intra.wellness.utils.ProfileHelper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MenthraFragment extends CoreTabFragment {
    private static final int MAX_MESSAGE_LENGTH = 4000;
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final OkHttpClient CHAT_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS).build();
    private final com.google.gson.Gson gson = new com.google.gson.Gson();
    private ChatMessageAdapter adapter;
    private RecyclerView recyclerChat;
    private TextInputEditText inputMessage;
    private ImageButton buttonSend;
    private Call activeCall;
    private boolean requestInFlight;
    private ChipGroup chatSuggestions;
    private View chatSuggestionsScroll;
    private boolean suggestionsDismissed;
    private ImageView headerAvatar;

    @Override protected int contentLayout() { return R.layout.activity_chatbot; }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        headerAvatar = view.findViewById(R.id.ivHeaderProfileAvatar);
        ProfileHelper.loadAvatar(requireContext(), headerAvatar);
        if (headerAvatar != null) headerAvatar.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            startActivity(new android.content.Intent(requireContext(), ProfileDetailsActivity.class));
        });
        recyclerChat = view.findViewById(R.id.recyclerChatMessages);
        inputMessage = view.findViewById(R.id.etChatMessage);
        buttonSend = view.findViewById(R.id.btnSendChatMessage);
        chatSuggestions = view.findViewById(R.id.chatSuggestions);
        chatSuggestionsScroll = view.findViewById(R.id.chatSuggestionsScroll);

        adapter = new ChatMessageAdapter();
        LinearLayoutManager layoutManager = new LinearLayoutManager(requireContext());
        layoutManager.setStackFromEnd(true);
        recyclerChat.setLayoutManager(layoutManager);
        recyclerChat.setAdapter(adapter);
        recyclerChat.setVisibility(View.GONE);
        chatSuggestionsScroll.setAlpha(1f);
        populateCheckinSuggestions();

        buttonSend.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            sendMessage();
        });
        inputMessage.setOnEditorActionListener((TextView v, int actionId, android.view.KeyEvent event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                HapticHelper.performTactileFeedback(inputMessage);
                sendMessage();
                return true;
            }
            return false;
        });
    }

    private void populateCheckinSuggestions() {
        if (chatSuggestions == null) return;
        String csv = CheckinDatabaseHelper.getInstance(requireContext()).getLatestCsvDimensions();
        int[] values = new int[7];
        try {
            String[] parts = csv == null ? new String[0] : csv.split(",");
            if (parts.length != 7) throw new IllegalArgumentException("missing check-in");
            for (int i = 0; i < 7; i++) values[i] = Integer.parseInt(parts[i].trim());
        } catch (Exception ignored) { values = null; }
        String[] suggestions;
        if (values == null) suggestions = new String[]{"Help me unwind", "I need a little motivation", "Help me focus"};
        else if (values[1] >= 7) suggestions = new String[]{"Help me calm my mind", "Can we take this one step at a time?", "I feel overwhelmed"};
        else if (values[0] <= 4) suggestions = new String[]{"I’ve been feeling low", "Help me find one small bright spot", "Can I talk this through?"};
        else if (values[2] <= 4 || values[5] <= 4) suggestions = new String[]{"I’m low on energy", "Help me get started gently", "What’s one small next step?"};
        else if (values[3] <= 4) suggestions = new String[]{"I’m having trouble focusing", "Help me clear my head", "Help me choose one priority"};
        else suggestions = new String[]{"Help me check in with myself", "I want to keep this good feeling", "What could support me today?"};
        for (String suggestion : suggestions) {
            Chip chip = new Chip(requireContext());
            chip.setText(suggestion);
            chip.setCheckable(false);
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                HapticHelper.performTactileFeedback(v);
                inputMessage.setText(suggestion);
                inputMessage.setSelection(suggestion.length());
                sendMessage();
            });
            chatSuggestions.addView(chip);
        }
    }

    private void sendMessage() {
        if (requestInFlight || inputMessage.getText() == null) return;
        String message = inputMessage.getText().toString().trim();
        if (message.length() < 2) { inputMessage.setError("Write a little more before sending."); return; }
        if (message.length() > MAX_MESSAGE_LENGTH) { inputMessage.setError("Please keep your message under 4,000 characters."); return; }

        dismissSuggestions();
        recyclerChat.setVisibility(View.VISIBLE);
        inputMessage.setError(null);
        inputMessage.setText("");
        adapter.add(ChatMessage.user(message));
        int pendingPosition = adapter.add(ChatMessage.pending());
        recyclerChat.scrollToPosition(adapter.getItemCount() - 1);
        setRequestInFlight(true);

        JSONObject json = new JSONObject();
        try { json.put("user_message", message); }
        catch (JSONException e) {
            adapter.replace(pendingPosition, ChatMessage.assistant("I couldn’t send that. Please try again."));
            setRequestInFlight(false);
            return;
        }
        FragmentActivity host = getActivity();
        if (host == null) { finishWithError(pendingPosition, "Please sign in and try again."); return; }
        RequestBody body = RequestBody.create(json.toString(), JSON);
        ClerkAuthBridge.refreshClerkSessionToken(host, new ClerkAuthBridge.TokenCallback() {
            @Override public void onTokenReady(String token) {
                if (!canUpdateUi()) return;
                Request request = new Request.Builder()
                        .url(SupabaseConfig.SUPABASE_BASE_URL + "/functions/v1/chat-guide")
                        .header("Authorization", "Bearer " + token)
                        .header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                        .header("Content-Type", "application/json")
                        .post(body).build();
                enqueueChatRequest(request, pendingPosition);
            }
            @Override public void onFailure(String message) {
                runOnHost(() -> finishWithError(pendingPosition, "Your sign-in session expired. Please sign in again."));
            }
        });
    }

    private void enqueueChatRequest(Request request, int pendingPosition) {
        activeCall = CHAT_CLIENT.newCall(request);
        activeCall.enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException error) {
                runOnHost(() -> finishWithError(pendingPosition,
                        "I couldn’t connect just now. Please check your connection and try again."));
            }
            @Override public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseJson = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    android.util.Log.w("ChatGuide", "Edge Function returned HTTP " + response.code());
                    runOnHost(() -> finishWithError(pendingPosition,
                            "The guide is unavailable right now. Please try again in a moment."));
                    return;
                }
                ChatGuideResponse answer;
                try { answer = gson.fromJson(responseJson, ChatGuideResponse.class); }
                catch (Exception ignored) { answer = null; }
                if (answer == null || isBlank(answer.getAnswer())) {
                    runOnHost(() -> finishWithError(pendingPosition, "I couldn’t read that response. Please try again."));
                    return;
                }
                ChatGuideResponse finalAnswer = answer;
                runOnHost(() -> {
                    if (!canUpdateUi()) return;
                    adapter.replace(pendingPosition, ChatMessage.assistant(finalAnswer.getAnswer()));
                    recyclerChat.scrollToPosition(adapter.getItemCount() - 1);
                    setRequestInFlight(false);
                });
            }
        });
    }

    private void runOnHost(Runnable action) {
        FragmentActivity activity = getActivity();
        if (activity != null) activity.runOnUiThread(action);
    }

    private boolean canUpdateUi() {
        FragmentActivity activity = getActivity();
        return isAdded() && getView() != null && adapter != null && recyclerChat != null
                && activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private void finishWithError(int position, String message) {
        if (!canUpdateUi()) return;
        adapter.replace(position, ChatMessage.assistant(message));
        recyclerChat.scrollToPosition(adapter.getItemCount() - 1);
        setRequestInFlight(false);
    }

    private void setRequestInFlight(boolean inFlight) {
        requestInFlight = inFlight;
        if (buttonSend != null) {
            buttonSend.setEnabled(!inFlight);
            buttonSend.setAlpha(inFlight ? .55f : 1f);
        }
    }

    private void dismissSuggestions() {
        if (suggestionsDismissed || chatSuggestionsScroll == null) return;
        suggestionsDismissed = true;
        chatSuggestionsScroll.animate().alpha(0f).translationY(-12f).setDuration(180L)
                .withEndAction(() -> chatSuggestionsScroll.setVisibility(View.GONE)).start();
    }

    private static boolean isBlank(String value) { return value == null || value.trim().isEmpty(); }

    @Override public void onResume() {
        super.onResume();
        if (headerAvatar != null) ProfileHelper.loadAvatar(requireContext(), headerAvatar);
    }

    @Override public void onDestroyView() {
        if (activeCall != null) activeCall.cancel();
        headerAvatar = null;
        recyclerChat = null;
        inputMessage = null;
        buttonSend = null;
        chatSuggestions = null;
        chatSuggestionsScroll = null;
        adapter = null;
        super.onDestroyView();
    }
}
