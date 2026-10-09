package com.intra.wellness.ui;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Base64;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.auth.ClerkAuthBridge;
import com.intra.wellness.data.CheckinDatabaseHelper;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.utils.HapticHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/** Real-time Gemini Live conversation. The Gemini API key remains in the Supabase function. */
public class VoiceCallActivity extends AppCompatActivity {
    private static final int REQUEST_MIC = 811;
    private static final int INPUT_RATE = 16000;
    private static final int OUTPUT_RATE = 24000;
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    // Use a clean client so OkHttp's body logger cannot print the short-lived Live token.
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .writeTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build();

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean muted = new AtomicBoolean(false);
    private final AtomicBoolean firstLiveFrameLogged = new AtomicBoolean(false);
    private final ExecutorService audioOutput = Executors.newSingleThreadExecutor();
    private boolean ended;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable setupTimeout = () -> {
        if (!ended && !running.get()) {
            android.util.Log.e("IntraVoice", "Gemini Live setup did not complete before timeout");
            showConnectionError("Gemini didn’t finish setting up the call. Please try again.");
        }
    };
    private TextView status;
    private TextView caption;
    private MaterialButton muteButton;
    private MaterialButton speakerButton;
    private WebSocket socket;
    private Call tokenCall;
    private AudioRecord recorder;
    private AudioTrack player;
    private AudioManager audioManager;
    private Thread recordingThread;
    // Calls start on the earpiece; tapping Speaker switches to loudspeaker and disables proximity blanking.
    private boolean speakerEnabled;
    private boolean audioModeConfigured;
    private ObjectAnimator haloPulse;
    private ObjectAnimator haloPulseY;
    private PowerManager.WakeLock proximityWakeLock;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_voice_call);
        android.widget.ImageView miraLogo = findViewById(R.id.ivMiraAnimatedLogo);
        Drawable logoDrawable = miraLogo.getDrawable();
        if (logoDrawable instanceof Animatable) ((Animatable) logoDrawable).start();
        status = findViewById(R.id.tvCallStatus);
        caption = findViewById(R.id.tvCallCaption);
        android.view.View halo = findViewById(R.id.callAvatarHalo);
        haloPulse = ObjectAnimator.ofFloat(halo, "scaleX", 0.90f, 1.12f);
        haloPulse.setDuration(1250);
        haloPulse.setRepeatMode(ValueAnimator.REVERSE);
        haloPulse.setRepeatCount(ValueAnimator.INFINITE);
        haloPulse.start();
        haloPulseY = ObjectAnimator.ofFloat(halo, "scaleY", 0.90f, 1.12f);
        haloPulseY.setDuration(1250);
        haloPulseY.setRepeatMode(ValueAnimator.REVERSE);
        haloPulseY.setRepeatCount(ValueAnimator.INFINITE);
        haloPulseY.start();
        muteButton = findViewById(R.id.btnCallMute);
        speakerButton = findViewById(R.id.btnCallSpeaker);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbarVoiceCall);
        toolbar.setNavigationOnClickListener(v -> { HapticHelper.performTactileFeedback(v); endCall(true); });
        findViewById(R.id.btnCallEnd).setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); endCall(true); });
        muteButton.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); toggleMute(); });
        speakerButton.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); toggleSpeaker(); });
        // Keep proximity behavior active from the moment the call screen opens, including
        // while the secure token and Live WebSocket are still connecting.
        applyCallAudioRoute();

        String latest = CheckinDatabaseHelper.getInstance(this).getLatestCsvDimensions();
        TextView context = findViewById(R.id.tvCallCheckinContext);
        context.setText(latest == null
                ? "No daily check-in yet. Mira will listen and learn from what you share now."
                : "Mira will gently keep your latest daily check-in in mind.");
        beginWithPermission();
    }

    private void beginWithPermission() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
            status.setText("Microphone access is needed for the call");
            return;
        }
        requestSessionToken();
    }

    @Override public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_MIC) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) requestSessionToken();
            else {
                Toast.makeText(this, "Microphone access is needed to speak with Mira.", Toast.LENGTH_LONG).show();
                endCall(true);
            }
        }
    }

    private void requestSessionToken() {
        status.setText("Connecting securely…");
        ClerkAuthBridge.refreshClerkSessionToken(this, new ClerkAuthBridge.TokenCallback() {
            @Override public void onTokenReady(String freshToken) {
                if (isFinishing() || ended) return;
                if (AuthManager.getTokenSubject(freshToken) == null) {
                    showConnectionError("Your sign-in session expired. Please sign in again.");
                    return;
                }
                requestSessionTokenWithAuth(freshToken);
            }

            @Override public void onFailure(String message) {
                if (!isFinishing() && !ended) {
                    android.util.Log.w("IntraVoice", "Could not refresh Clerk session before Mira call");
                    showConnectionError("Your sign-in session expired. Please sign in again.");
                }
            }
        });
    }

    private void requestSessionTokenWithAuth(String authToken) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("checkin_csv", CheckinDatabaseHelper.getInstance(this).getLatestCsvDimensions());
        } catch (Exception ignored) {}
        Request request = new Request.Builder()
                .url(SupabaseConfig.SUPABASE_BASE_URL + "/functions/v1/voice-session-token")
                .header("Authorization", "Bearer " + authToken)
                .header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .post(RequestBody.create(payload.toString(), JSON))
                .build();
        tokenCall = CLIENT.newCall(request);
        tokenCall.enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> showConnectionError("Couldn’t reach the voice service. Check your connection and try again."));
            }
            @Override public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String body = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    android.util.Log.e("IntraVoice", "Token request HTTP " + response.code() + ": " + body);
                    String failure = "Voice setup failed (HTTP " + response.code() + ").";
                    try {
                        JSONObject error = new JSONObject(body);
                        if (error.has("provider_http_status")) {
                            failure += " Gemini returned " + error.optInt("provider_http_status")
                                    + " (" + error.optString("provider_status", "UNKNOWN") + ").";
                        } else if (response.code() == 404) {
                            failure = "The voice service is not deployed yet (HTTP 404).";
                        } else if (response.code() == 401 || response.code() == 403) {
                            failure = "The voice service rejected this session (HTTP " + response.code() + ").";
                        }
                    } catch (Exception ignored) {}
                    String visibleFailure = failure;
                    runOnUiThread(() -> showConnectionError(visibleFailure));
                    return;
                }
                try {
                    String token = new JSONObject(body).getString("token");
                    runOnUiThread(() -> connectLiveSession(token));
                } catch (Exception e) {
                    runOnUiThread(() -> showConnectionError("The voice service returned an invalid session."));
                }
            }
        });
    }

    private void connectLiveSession(String token) {
        if (ended || isFinishing()) return;
        try {
            // Gemini accepts ephemeral tokens through the Token authorization scheme.
            // Keeping it out of the URL also avoids query encoding edge cases and URL logs.
            Request request = new Request.Builder()
                    .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained")
                    .header("Authorization", "Token " + token)
                    .build();
            socket = CLIENT.newWebSocket(request, new WebSocketListener() {
                @Override public void onOpen(@NonNull WebSocket webSocket, @NonNull Response response) {
                    try {
                        JSONObject setup = new JSONObject();
                        JSONObject config = new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"));
                        setup.put("setup", new JSONObject()
                                .put("model", "models/gemini-3.8-live")
                                .put("generationConfig", config)
                                .put("inputAudioTranscription", new JSONObject())
                                .put("outputAudioTranscription", new JSONObject()));
                        if (!webSocket.send(setup.toString())) {
                            showConnectionError("Couldn’t send setup to Gemini. Please try again.");
                            return;
                        }
                        mainHandler.postDelayed(setupTimeout, 15_000);
                        android.util.Log.d("IntraVoice", "Live WebSocket opened; awaiting setupComplete");
                        runOnUiThread(() -> status.setText("Starting your call…"));
                    } catch (Exception e) {
                        runOnUiThread(() -> showConnectionError("Couldn’t start the voice session."));
                    }
                }

                @Override public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                    android.util.Log.d("IntraVoice", "Received Live API text frame");
                    handleLiveMessage(webSocket, text);
                }

                @Override public void onMessage(@NonNull WebSocket webSocket, @NonNull ByteString bytes) {
                    android.util.Log.d("IntraVoice", "Received Live API binary frame");
                    handleLiveMessage(webSocket, bytes.utf8());
                }

                @Override public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, Response response) {
                    mainHandler.removeCallbacks(setupTimeout);
                    int responseCode = response == null ? -1 : response.code();
                    // Avoid logging the exception/URL because it may contain the short-lived token.
                    android.util.Log.e("IntraVoice", "Live WebSocket failed; HTTP " + responseCode
                            + " (" + t.getClass().getSimpleName() + ")");
                    String message = responseCode > 0
                            ? "Gemini could not open the call (HTTP " + responseCode + "). Please try again."
                            : "The call connection dropped. Please try again.";
                    runOnUiThread(() -> showConnectionError(message));
                }

                @Override public void onClosed(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
                    mainHandler.removeCallbacks(setupTimeout);
                    if (!ended) runOnUiThread(() -> showConnectionError("The call ended."));
                }
            });
        } catch (Exception e) {
            showConnectionError("Couldn’t open the voice session.");
        }
    }

    private void handleLiveMessage(WebSocket webSocket, String raw) {
        try {
            JSONObject root = new JSONObject(raw);
            if (firstLiveFrameLogged.compareAndSet(false, true)) {
                StringBuilder fields = new StringBuilder();
                java.util.Iterator<String> keys = root.keys();
                while (keys.hasNext()) {
                    if (fields.length() > 0) fields.append(',');
                    fields.append(keys.next());
                }
                // Log message shape only; never log transcripts, audio, check-in data, or tokens.
                android.util.Log.d("IntraVoice", "First Gemini Live frame fields: " + fields);
            }
            JSONObject apiError = root.optJSONObject("error");
            if (apiError != null) {
                int code = apiError.optInt("code", -1);
                String detail = apiError.optString("message", "Gemini rejected the Live session setup.")
                        .replaceAll("\\s+", " ").trim();
                if (detail.length() > 180) detail = detail.substring(0, 180);
                android.util.Log.e("IntraVoice", "Gemini Live error " + code + ": " + detail);
                String visibleError = "Gemini call setup failed" + (code > 0 ? " (" + code + ")" : "") + ".";
                runOnUiThread(() -> showConnectionError(visibleError));
                return;
            }
            if (root.has("setupComplete")) {
                mainHandler.removeCallbacks(setupTimeout);
                android.util.Log.d("IntraVoice", "Gemini Live setup completed");
                runOnUiThread(() -> beginLiveAudio(webSocket));
            }
            JSONObject content = root.optJSONObject("serverContent");
            if (content == null) return;
            JSONObject outputTranscript = content.optJSONObject("outputTranscription");
            if (outputTranscript != null) {
                String spoken = outputTranscript.optString("text", "").trim();
                if (!spoken.isEmpty()) runOnUiThread(() -> caption.setText(spoken));
            }
            JSONObject inputTranscript = content.optJSONObject("inputTranscription");
            if (inputTranscript != null && !inputTranscript.optString("text", "").trim().isEmpty()) {
                runOnUiThread(() -> status.setText("I’m listening…"));
            }
            JSONObject modelTurn = content.optJSONObject("modelTurn");
            JSONArray parts = modelTurn == null ? null : modelTurn.optJSONArray("parts");
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject inline = parts.optJSONObject(i) == null ? null : parts.optJSONObject(i).optJSONObject("inlineData");
                    if (inline == null) continue;
                    byte[] pcm = Base64.decode(inline.optString("data", ""), Base64.DEFAULT);
                    audioOutput.execute(() -> playPcm(pcm));
                }
            }
            if (content.optBoolean("turnComplete", false)) runOnUiThread(() -> status.setText("Listening"));
        } catch (Exception e) {
            android.util.Log.w("IntraVoice", "Could not parse Live API message", e);
        }
    }

    private void beginLiveAudio(WebSocket webSocket) {
        if (ended || running.get()) return;
        configureAudio();
        running.set(true);
        applyCallAudioRoute();
        try {
            JSONObject start = new JSONObject().put("realtimeInput", new JSONObject()
                    .put("text", "Begin this supportive call with a warm, brief greeting."));
            webSocket.send(start.toString());
        } catch (Exception ignored) {}
        startRecording();
        status.setText("Listening");
    }

    private void configureAudio() {
        if (audioModeConfigured) return;
        audioModeConfigured = true;
        if (audioManager != null) {
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
        }
        applyCallAudioRoute();
        int outputMin = AudioTrack.getMinBufferSize(OUTPUT_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int outputBuffer = Math.max(outputMin, OUTPUT_RATE / 2);
        player = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(outputBuffer).setTransferMode(AudioTrack.MODE_STREAM).build();
        player.play();
    }

    private void startRecording() {
        int min = AudioRecord.getMinBufferSize(INPUT_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufferBytes = Math.max(min, INPUT_RATE / 2);
        recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, INPUT_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferBytes);
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            showConnectionError("Couldn’t start the microphone.");
            return;
        }
        recorder.startRecording();
        recordingThread = new Thread(() -> {
            byte[] chunk = new byte[3200]; // 100 ms of 16 kHz mono PCM16
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                int read = recorder.read(chunk, 0, chunk.length);
                if (read <= 0 || muted.get()) continue;
                WebSocket currentSocket = socket;
                if (currentSocket == null) continue;
                byte[] sample = new byte[read];
                System.arraycopy(chunk, 0, sample, 0, read);
                try {
                    JSONObject audio = new JSONObject().put("data", Base64.encodeToString(sample, Base64.NO_WRAP))
                            .put("mimeType", "audio/pcm;rate=16000");
                    currentSocket.send(new JSONObject().put("realtimeInput", new JSONObject().put("audio", audio)).toString());
                } catch (Exception ignored) {}
            }
        }, "IntraVoiceMic");
        recordingThread.start();
    }

    private void playPcm(byte[] pcm) {
        AudioTrack current = player;
        if (current == null || pcm.length == 0) return;
        int offset = 0;
        while (offset < pcm.length && running.get()) {
            int written = current.write(pcm, offset, pcm.length - offset);
            if (written <= 0) break;
            offset += written;
        }
    }

    private void toggleMute() {
        boolean nowMuted = !muted.get();
        muted.set(nowMuted);
        muteButton.setText(nowMuted ? "Unmute" : "Mute");
        muteButton.setIconResource(nowMuted ? android.R.drawable.ic_lock_silent_mode : android.R.drawable.ic_btn_speak_now);
        status.setText(nowMuted ? "Microphone muted" : (running.get() ? "Listening" : "Connecting…"));
    }

    private void toggleSpeaker() {
        speakerEnabled = !speakerEnabled;
        applyCallAudioRoute();
        speakerButton.setText(speakerEnabled ? "Earpiece" : "Speaker");
    }

    private void applyCallAudioRoute() {
        if (audioManager != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                if (speakerEnabled) {
                    boolean routedToSpeaker = false;
                    for (android.media.AudioDeviceInfo device : audioManager.getAvailableCommunicationDevices()) {
                        if (device.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                            routedToSpeaker = audioManager.setCommunicationDevice(device);
                            break;
                        }
                    }
                    if (!routedToSpeaker) audioManager.setSpeakerphoneOn(true);
                } else {
                    audioManager.clearCommunicationDevice();
                    audioManager.setSpeakerphoneOn(false);
                }
            } else {
                audioManager.setSpeakerphoneOn(speakerEnabled);
            }
        }
        if (speakerEnabled) {
            if (proximityWakeLock != null && proximityWakeLock.isHeld()) proximityWakeLock.release();
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            return;
        }

        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (proximityWakeLock == null) {
            PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
            if (powerManager != null && powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximityWakeLock = powerManager.newWakeLock(
                        PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "Intra:CallProximity");
                proximityWakeLock.setReferenceCounted(false);
            }
        }
        if (proximityWakeLock != null && !proximityWakeLock.isHeld()) {
            proximityWakeLock.acquire(4L * 60L * 60L * 1000L);
        }
    }

    private void showConnectionError(String message) {
        if (ended || isFinishing() || isDestroyed()) return;
        status.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        endCall(false);
    }

    private void endCall(boolean closeScreen) {
        if (ended) {
            if (closeScreen && !isFinishing()) finish();
            return;
        }
        ended = true;
        if (haloPulse != null) haloPulse.cancel();
        if (haloPulseY != null) haloPulseY.cancel();
        mainHandler.removeCallbacks(setupTimeout);
        running.set(false);
        if (tokenCall != null) tokenCall.cancel();
        if (socket != null) socket.close(1000, "Call ended");
        if (recordingThread != null) recordingThread.interrupt();
        try { if (recorder != null) { recorder.stop(); recorder.release(); } } catch (Exception ignored) {}
        recorder = null;
        try { if (player != null) { player.pause(); player.flush(); player.stop(); player.release(); } } catch (Exception ignored) {}
        player = null;
        if (audioManager != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) audioManager.clearCommunicationDevice();
            audioManager.setSpeakerphoneOn(false);
            audioManager.setMode(AudioManager.MODE_NORMAL);
        }
        if (proximityWakeLock != null && proximityWakeLock.isHeld()) proximityWakeLock.release();
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        audioModeConfigured = false;
        audioOutput.shutdownNow();
        if (closeScreen && !isFinishing()) finish();
    }

    @Override protected void onDestroy() {
        endCall(false);
        super.onDestroy();
    }
}
