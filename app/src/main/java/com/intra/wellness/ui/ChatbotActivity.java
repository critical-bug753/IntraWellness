package com.intra.wellness.ui;

import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;
import com.intra.wellness.R;
import com.intra.wellness.models.ChatGuideResponse;
import com.intra.wellness.models.ChatMessage;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.utils.HapticHelper;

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

public class ChatbotActivity extends AppCompatActivity {
    private static final int MAX_MESSAGE_LENGTH = 4000;
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final OkHttpClient CHAT_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build();

    private final com.google.gson.Gson gson = new com.google.gson.Gson();
    private ChatMessageAdapter adapter;
    private RecyclerView recyclerChat;
    private TextInputEditText inputMessage;
    private ImageButton buttonSend;
    private Call activeCall;
    private boolean requestInFlight;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chatbot);

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbarChatbot);
        toolbar.setNavigationOnClickListener(v -> finish());
        recyclerChat = findViewById(R.id.recyclerChatMessages);
        inputMessage = findViewById(R.id.etChatMessage);
        buttonSend = findViewById(R.id.btnSendChatMessage);

        adapter = new ChatMessageAdapter();
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        recyclerChat.setLayoutManager(layoutManager);
        recyclerChat.setAdapter(adapter);
        adapter.add(ChatMessage.assistant(
                "A space to talk through what’s on your mind.",
                "Share as much or as little as you like. I’ll help you identify one practical next step."));

        buttonSend.setOnClickListener(v -> {
            HapticHelper.performTactileFeedback(v);
            sendMessage();
        });
        inputMessage.setOnEditorActionListener((TextView v, int actionId, android.view.KeyEvent event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage();
                return true;
            }
            return false;
        });
    }

    private void sendMessage() {
        if (requestInFlight || inputMessage.getText() == null) return;
        String message = inputMessage.getText().toString().trim();
        if (message.length() < 2) {
            inputMessage.setError("Write a little more before sending.");
            return;
        }
        if (message.length() > MAX_MESSAGE_LENGTH) {
            inputMessage.setError("Please keep your message under 4,000 characters.");
            return;
        }

        inputMessage.setError(null);
        inputMessage.setText("");
        adapter.add(ChatMessage.user(message));
        int pendingPosition = adapter.add(ChatMessage.pending());
        recyclerChat.scrollToPosition(adapter.getItemCount() - 1);
        setRequestInFlight(true);

        JSONObject json = new JSONObject();
        try {
            json.put("user_message", message);
        } catch (JSONException e) {
            adapter.replace(pendingPosition, ChatMessage.assistant("Message not sent", "Please try again."));
            setRequestInFlight(false);
            return;
        }

        RequestBody body = RequestBody.create(json.toString(), JSON);
        Request request = new Request.Builder()
                .url(SupabaseConfig.SUPABASE_BASE_URL + "/functions/v1/chat-guide")
                .header("Authorization", "Bearer " + SupabaseConfig.SUPABASE_ANON_KEY)
                .header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .header("Content-Type", "application/json")
                .post(body)
                .build();

        activeCall = CHAT_CLIENT.newCall(request);
        activeCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException error) {
                runOnUiThread(() -> finishWithError(pendingPosition,
                        "I couldn’t connect just now. Please check your connection and try again."));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseJson = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    android.util.Log.w("ChatGuide", "Edge Function returned HTTP " + response.code());
                    runOnUiThread(() -> finishWithError(pendingPosition,
                            "The guide is unavailable right now. Please try again in a moment."));
                    return;
                }

                ChatGuideResponse answer;
                try {
                    answer = gson.fromJson(responseJson, ChatGuideResponse.class);
                } catch (Exception parseError) {
                    answer = null;
                }
                if (answer == null || isBlank(answer.getProblemIdentified()) || isBlank(answer.getSolution())) {
                    runOnUiThread(() -> finishWithError(pendingPosition,
                            "I couldn’t read that response. Please try again."));
                    return;
                }
                ChatGuideResponse finalAnswer = answer;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    adapter.replace(pendingPosition, ChatMessage.assistant(
                            finalAnswer.getProblemIdentified(), finalAnswer.getSolution()));
                    recyclerChat.scrollToPosition(adapter.getItemCount() - 1);
                    setRequestInFlight(false);
                });
            }
        });
    }

    private void finishWithError(int position, String message) {
        if (isFinishing() || isDestroyed()) return;
        adapter.replace(position, ChatMessage.assistant("The message wasn’t answered", message));
        recyclerChat.scrollToPosition(adapter.getItemCount() - 1);
        setRequestInFlight(false);
    }

    private void setRequestInFlight(boolean inFlight) {
        requestInFlight = inFlight;
        buttonSend.setEnabled(!inFlight);
        buttonSend.setAlpha(inFlight ? 0.55f : 1f);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    protected void onDestroy() {
        if (activeCall != null) activeCall.cancel();
        super.onDestroy();
    }
}
