package com.intra.wellness.music;

import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intra.wellness.BuildConfig;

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

/** Search YouTube's supported Data API; this class never scrapes YouTube HTML. */
public final class YouTubeWebSearchEngine {
    private static final String API_URL = "https://www.googleapis.com/youtube/v3/search";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    // Deliberately separate from SupabaseConfig: its BODY logger would log the API key in the URL.
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build();

    private YouTubeWebSearchEngine() { }

    public interface SearchCallback {
        void onResults(List<YouTubeTrack> tracks);
        void onError(String error);
    }

    public static void searchWeb(String query, SearchCallback callback) {
        String normalizedQuery = query == null ? "" : query.trim();
        if (normalizedQuery.isEmpty()) {
            MAIN.post(() -> callback.onResults(new ArrayList<>()));
            return;
        }

        String apiKey = BuildConfig.YOUTUBE_API_KEY;
        if (apiKey == null || apiKey.trim().isEmpty()) {
            MAIN.post(() -> callback.onError(
                    "Add YOUTUBE_API_KEY to the root local-secrets.properties file, then rebuild."));
            return;
        }

        HttpUrl url = HttpUrl.parse(API_URL).newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("type", "video")
                .addQueryParameter("videoEmbeddable", "true")
                .addQueryParameter("maxResults", "20")
                .addQueryParameter("q", normalizedQuery)
                .addQueryParameter("key", apiKey.trim())
                .build();

        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("X-Android-Package", "com.intra.wellness")
                // Google requires both identity headers when the API key is Android-app restricted.
                .header("X-Android-Cert", "71A52D81C5EE7743FFA64FAF3F055F42E2447744")
                .get()
                .build();

        HTTP.newCall(request).enqueue(new Callback() {
            @Override public void onFailure(Call call, IOException error) {
                MAIN.post(() -> callback.onError("YouTube search failed: " + error.getMessage()));
            }

            @Override public void onResponse(Call call, Response response) throws IOException {
                String responseBody = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    MAIN.post(() -> callback.onError(readApiError(response.code(), responseBody)));
                    return;
                }
                try {
                    List<YouTubeTrack> tracks = parseResults(responseBody);
                    MAIN.post(() -> callback.onResults(tracks));
                } catch (Exception error) {
                    MAIN.post(() -> callback.onError("YouTube returned an unreadable search response."));
                }
            }
        });
    }

    private static List<YouTubeTrack> parseResults(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray items = root.has("items") && root.get("items").isJsonArray()
                ? root.getAsJsonArray("items") : new JsonArray();
        List<YouTubeTrack> tracks = new ArrayList<>();
        for (JsonElement element : items) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            JsonObject id = object(item, "id");
            JsonObject snippet = object(item, "snippet");
            String videoId = string(id, "videoId");
            String title = string(snippet, "title");
            if (videoId.isEmpty() || title.isEmpty()) continue;

            JsonObject thumbnails = object(snippet, "thumbnails");
            String thumbnail = firstNonEmpty(
                    string(object(thumbnails, "high"), "url"),
                    string(object(thumbnails, "medium"), "url"),
                    string(object(thumbnails, "default"), "url"),
                    "https://img.youtube.com/vi/" + videoId + "/hqdefault.jpg");
            tracks.add(new YouTubeTrack(videoId, title, string(snippet, "channelTitle"), "", thumbnail));
        }
        return tracks;
    }

    private static String readApiError(int statusCode, String body) {
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            JsonObject error = object(root, "error");
            String message = string(error, "message");
            if (!message.isEmpty()) return "YouTube API HTTP " + statusCode + ": " + message;
        } catch (Exception ignored) { }
        return "YouTube API returned HTTP " + statusCode + ". Check the API key, restrictions, and quota.";
    }

    private static JsonObject object(JsonObject parent, String name) {
        return parent != null && parent.has(name) && parent.get(name).isJsonObject()
                ? parent.getAsJsonObject(name) : new JsonObject();
    }

    private static String string(JsonObject object, String name) {
        return object != null && object.has(name) && !object.get(name).isJsonNull()
                ? object.get(name).getAsString() : "";
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) if (value != null && !value.isEmpty()) return value;
        return "";
    }
}
