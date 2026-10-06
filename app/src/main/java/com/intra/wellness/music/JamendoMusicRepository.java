package com.intra.wellness.music;

import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intra.wellness.network.SupabaseConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class JamendoMusicRepository {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build();
    private JamendoMusicRepository() { }

    public interface CallbackResult {
        void onSuccess(List<LocalAudioTrack> tracks);
        void onError(String message);
    }

    public static void search(String query, CallbackResult callback) { request("search", query, null, callback); }
    public static void similar(long jamendoTrackId, CallbackResult callback) { request("similar", null, jamendoTrackId, callback); }

    private static void request(String mode, String query, Long trackId, CallbackResult callback) {
        HttpUrl.Builder url = HttpUrl.parse(SupabaseConfig.SUPABASE_BASE_URL + "/functions/v1/jamendo-catalog").newBuilder()
                .addQueryParameter("mode", mode);
        if (query != null && !query.trim().isEmpty()) url.addQueryParameter("q", query.trim());
        if (trackId != null) url.addQueryParameter("id", String.valueOf(trackId));
        Request request = new Request.Builder().url(url.build())
                .header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .header("Authorization", "Bearer " + SupabaseConfig.SUPABASE_ANON_KEY)
                .header("Accept", "application/json").get().build();
        HTTP.newCall(request).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException e) {
                MAIN.post(() -> callback.onError("Jamendo request failed: " + e.getMessage()));
            }
            @Override public void onResponse(Call call, Response response) throws IOException {
                String body = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    String message = "Jamendo request returned HTTP " + response.code();
                    try {
                        JsonObject errorBody = JsonParser.parseString(body).getAsJsonObject();
                        if (errorBody.has("error") && !errorBody.get("error").isJsonNull()) {
                            message = "Jamendo: " + errorBody.get("error").getAsString();
                        } else if (response.code() == 503) {
                            message = "Jamendo is not configured yet. Add JAMENDO_CLIENT_ID to the Supabase function secrets.";
                        }
                    } catch (Exception ignored) { }
                    final String failureMessage = message;
                    MAIN.post(() -> callback.onError(failureMessage));
                    return;
                }
                try {
                    JsonObject root = JsonParser.parseString(body).getAsJsonObject();
                    JsonArray results = root.has("results") && root.get("results").isJsonArray()
                            ? root.getAsJsonArray("results") : new JsonArray();
                    List<LocalAudioTrack> tracks = new ArrayList<>();
                    for (JsonElement element : results) {
                        if (!element.isJsonObject()) continue;
                        JsonObject item = element.getAsJsonObject();
                        String audio = string(item, "audio"), idText = string(item, "id");
                        if (audio.isEmpty() || idText.isEmpty()) continue;
                        long id = Long.parseLong(idText);
                        tracks.add(new LocalAudioTrack(id, string(item, "name"), string(item, "artist_name"),
                                string(item, "album_name"), number(item, "duration") * 1000L,
                                uri(string(item, "image")), audio, string(item, "lyrics"), string(item, "license_ccurl")));
                    }
                    MAIN.post(() -> callback.onSuccess(tracks));
                } catch (Exception e) { MAIN.post(() -> callback.onError("Could not read Jamendo results.")); }
            }
        });
    }

    private static String string(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : "";
    }
    private static int number(JsonObject obj, String key) {
        try { return obj.has(key) ? obj.get(key).getAsInt() : 0; } catch (Exception ignored) { return 0; }
    }
    private static Uri uri(String value) { return value.isEmpty() ? null : Uri.parse(value); }
}
