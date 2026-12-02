package com.intra.wellness.music;

import android.os.Handler;
import android.os.Looper;
import androidx.fragment.app.FragmentActivity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intra.wellness.network.SupabaseConfig;
import com.intra.wellness.auth.ClerkAuthBridge;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Requests AI-generated music recommendations through Supabase. */
public final class AiMusicSuggestionRepository {
    private static final String FUNCTION_URL = SupabaseConfig.SUPABASE_BASE_URL
            + "/functions/v1/ai-music-suggester";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(65, TimeUnit.SECONDS)
            .build();

    private AiMusicSuggestionRepository() { }

    public interface CallbackResult {
        void onSuccess(List<YouTubeTrack> songs);
        void onError(String message);
    }

    public static void suggest(FragmentActivity activity, String query, CallbackResult callback) {
        ClerkAuthBridge.refreshClerkSessionToken(activity, new ClerkAuthBridge.TokenCallback() {
            @Override public void onTokenReady(String token) { sendRequest(query, token, callback); }
            @Override public void onFailure(String message) { MAIN.post(() -> callback.onError("Please sign in again to get recommendations.")); }
        });
    }

    private static void sendRequest(String query, String token, CallbackResult callback) {
        try {
            JsonObject body = new JsonObject();
            body.addProperty("query", query == null ? "" : query.trim());
            Request request = new Request.Builder()
                    .url(FUNCTION_URL)
                    .header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json")
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();

            HTTP.newCall(request).enqueue(new Callback() {
                @Override public void onFailure(Call call, IOException error) {
                    MAIN.post(() -> callback.onError("AI recommendations could not be reached."));
                }

                @Override public void onResponse(Call call, Response response) throws IOException {
                    String responseText = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        MAIN.post(() -> callback.onError(readError(response.code(), responseText)));
                        return;
                    }
                    try {
                        JsonObject root = JsonParser.parseString(responseText).getAsJsonObject();
                        JsonArray songsJson = root.has("songs") && root.get("songs").isJsonArray()
                                ? root.getAsJsonArray("songs") : new JsonArray();
                        if (songsJson.size() != 25) {
                            MAIN.post(() -> callback.onError(
                                    "Gemini did not return exactly 25 songs."));
                            return;
                        }
                        List<YouTubeTrack> songs = new ArrayList<>();
                        Set<String> seenIds = new HashSet<>();
                        for (JsonElement element : songsJson) {
                            if (!element.isJsonObject()) continue;
                            JsonObject song = element.getAsJsonObject();
                            String id = string(song, "youtube_id");
                            if (!id.matches("[A-Za-z0-9_-]{11}") || !seenIds.add(id)) continue;
                            String title = string(song, "title");
                            if (title.isEmpty()) continue;
                            String url = string(song, "url");
                            String expectedUrl = "https://www.youtube.com/watch?v=" + id;
                            String thumbnail = "https://img.youtube.com/vi/" + id + "/hqdefault.jpg";
                            if (!url.equals(expectedUrl)) continue;
                            songs.add(new YouTubeTrack(id, title, string(song, "artist"), "",
                                    thumbnail, url));
                        }
                        if (songs.size() != 25) {
                            MAIN.post(() -> callback.onError(
                                    "Gemini returned incomplete or invalid YouTube IDs."));
                        } else {
                            MAIN.post(() -> callback.onSuccess(songs));
                        }
                    } catch (Exception error) {
                        MAIN.post(() -> callback.onError("Could not read AI recommendations."));
                    }
                }
            });
        } catch (Exception error) {
            MAIN.post(() -> callback.onError("Could not prepare AI recommendations."));
        }
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString() : "";
    }

    private static String readError(int statusCode, String body) {
        try {
            JsonObject error = JsonParser.parseString(body).getAsJsonObject();
            if (error.has("error") && !error.get("error").isJsonNull()) {
                return error.get("error").getAsString();
            }
        } catch (Exception ignored) { }
        return "AI recommendations failed (HTTP " + statusCode + ").";
    }
}
