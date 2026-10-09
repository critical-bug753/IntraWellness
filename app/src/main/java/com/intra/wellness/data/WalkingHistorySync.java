package com.intra.wellness.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.intra.wellness.auth.AuthManager;
import com.intra.wellness.network.SupabaseConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Keeps local step totals available offline and merges them with Supabase history. */
public final class WalkingHistorySync {
    private static final String PREFERENCES = "intra_walk_history";
    private static final long MIN_WRITE_INTERVAL_MS = 20_000L;
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    public interface HistoryCallback {
        void onLoaded(@NonNull Map<String, Integer> stepsByDate);
    }

    private final Context appContext;
    private final SharedPreferences preferences;
    private final AuthManager authManager;
    private final Map<String, Long> lastWriteAt = new HashMap<>();
    private final Map<String, Integer> queuedWrites = new HashMap<>();
    private final Map<String, Boolean> requestsInFlight = new HashMap<>();

    public WalkingHistorySync(@NonNull Context context) {
        appContext = context.getApplicationContext();
        preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        authManager = new AuthManager(appContext);
    }

    public void loadAndMerge(@NonNull HistoryCallback callback) {
        String userId = authManager.getUserId();
        HttpUrl baseUrl = HttpUrl.parse(SupabaseConfig.REST_URL + "walking_step_history");
        if (userId == null || userId.trim().isEmpty() || baseUrl == null) {
            callback.onLoaded(readLocalHistory());
            return;
        }

        HttpUrl url = baseUrl.newBuilder()
                .addQueryParameter("select", "activity_date,steps")
                .addQueryParameter("user_id", "eq." + userId)
                .addQueryParameter("order", "activity_date.desc")
                .addQueryParameter("limit", "1000")
                .build();
        Request request = new Request.Builder().url(url)
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + authManager.getAccessToken())
                .get().build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onLoaded(readLocalHistory());
            }

            @Override public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (Response closeable = response) {
                    if (!closeable.isSuccessful() || closeable.body() == null) {
                        callback.onLoaded(readLocalHistory());
                        return;
                    }
                    JSONArray rows = new JSONArray(closeable.body().string());
                    Map<String, Integer> remote = new TreeMap<>((a, b) -> b.compareTo(a));
                    for (int i = 0; i < rows.length(); i++) {
                        JSONObject row = rows.optJSONObject(i);
                        if (row == null) continue;
                        String date = row.optString("activity_date", "");
                        int steps = row.optInt("steps", 0);
                        if (date.matches("\\d{4}-\\d{2}-\\d{2}") && steps >= 0) remote.put(date, steps);
                    }
                    Map<String, Integer> local = readLocalHistory();
                    Map<String, Integer> merged = new TreeMap<>((a, b) -> b.compareTo(a));
                    merged.putAll(remote);
                    for (Map.Entry<String, Integer> entry : local.entrySet()) {
                        int remoteSteps = remote.containsKey(entry.getKey()) ? remote.get(entry.getKey()) : -1;
                        int selected = Math.max(entry.getValue(), remoteSteps);
                        merged.put(entry.getKey(), selected);
                        if (entry.getValue() > remoteSteps) upsert(entry.getKey(), entry.getValue(), true);
                    }
                    saveLocalHistory(merged);
                    callback.onLoaded(merged);
                } catch (Exception e) {
                    callback.onLoaded(readLocalHistory());
                }
            }
        });
    }

    /** Persists locally every time, and sends a throttled date-level upsert to Supabase. */
    public void saveDay(@NonNull String date, int steps, boolean forceRemoteWrite) {
        int safeSteps = Math.max(0, steps);
        preferences.edit().putInt(date, safeSteps).apply();
        upsert(date, safeSteps, forceRemoteWrite);
    }

    private synchronized void upsert(String date, int steps, boolean force) {
        String userId = authManager.getUserId();
        if (userId == null || userId.trim().isEmpty()) return;

        long now = System.currentTimeMillis();
        Long last = lastWriteAt.get(date);
        if (!force && last != null && now - last < MIN_WRITE_INTERVAL_MS) return;
        if (Boolean.TRUE.equals(requestsInFlight.get(date))) {
            queuedWrites.put(date, steps);
            return;
        }
        requestsInFlight.put(date, true);
        lastWriteAt.put(date, now);

        HttpUrl baseUrl = HttpUrl.parse(SupabaseConfig.REST_URL + "walking_step_history");
        if (baseUrl == null) {
            requestsInFlight.remove(date);
            return;
        }
        HttpUrl url = baseUrl.newBuilder()
                .addQueryParameter("on_conflict", "user_id,activity_date")
                .build();
        JSONObject row = new JSONObject();
        try {
            row.put("user_id", userId);
            row.put("activity_date", date);
            row.put("steps", steps);
        } catch (Exception ignored) {
            requestsInFlight.remove(date);
            return;
        }

        Request request = new Request.Builder().url(url)
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer " + authManager.getAccessToken())
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(RequestBody.create(row.toString(), JSON)).build();
        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call call, @NonNull IOException e) {
                completeWrite(date);
            }

            @Override public void onResponse(@NonNull Call call, @NonNull Response response) {
                response.close();
                completeWrite(date);
            }
        });
    }

    private void completeWrite(String date) {
        Integer queued;
        synchronized (this) {
            requestsInFlight.remove(date);
            queued = queuedWrites.remove(date);
        }
        if (queued != null) upsert(date, queued, true);
    }

    private Map<String, Integer> readLocalHistory() {
        Map<String, Integer> history = new TreeMap<>((a, b) -> b.compareTo(a));
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            Object value = entry.getValue();
            if (entry.getKey().matches("\\d{4}-\\d{2}-\\d{2}") && value instanceof Integer) {
                history.put(entry.getKey(), (Integer) value);
            }
        }
        return history;
    }

    private void saveLocalHistory(Map<String, Integer> history) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, Integer> entry : history.entrySet()) editor.putInt(entry.getKey(), entry.getValue());
        editor.apply();
    }
}
