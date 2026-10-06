package com.intra.wellness.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.util.Log;
import android.widget.ImageView;

import com.google.gson.JsonObject;
import com.intra.wellness.R;
import com.intra.wellness.network.SupabaseConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ProfileHelper {

    private static final String TAG = "ProfileHelper";
    private static final String PREF_PROFILE = "intra_user_profile_prefs";
    private static final String KEY_USER_NAME = "saved_user_name";
    private static final String KEY_AVATAR_PATH = "saved_avatar_local_path";
    private static final String AVATAR_FILENAME = "intra_user_avatar.jpg";

    public static boolean saveAvatarFromUri(Context context, Uri sourceUri, String userId, String email, String token) {
        if (context == null || sourceUri == null) return false;

        try {
            InputStream is = context.getContentResolver().openInputStream(sourceUri);
            if (is == null) return false;

            Bitmap bitmap = BitmapFactory.decodeStream(is);
            is.close();
            if (bitmap == null) return false;

            // Scale to avatar dimensions (250x250 max)
            int maxDim = 250;
            float scale = Math.min((float) maxDim / bitmap.getWidth(), (float) maxDim / bitmap.getHeight());
            int newWidth = Math.round(bitmap.getWidth() * Math.min(1.0f, scale));
            int newHeight = Math.round(bitmap.getHeight() * Math.min(1.0f, scale));
            Bitmap scaledBitmap = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);

            // 1. Save local file in internal app storage
            File localFile = new File(context.getFilesDir(), AVATAR_FILENAME);
            FileOutputStream fos = new FileOutputStream(localFile);
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos);
            fos.flush();
            fos.close();

            SharedPreferences prefs = context.getSharedPreferences(PREF_PROFILE, Context.MODE_PRIVATE);
            prefs.edit().putString(KEY_AVATAR_PATH, localFile.getAbsolutePath()).apply();

            // 2. Base64 encode for Supabase database storage
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 70, baos);
            String base64Image = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);

            syncProfileToSupabase(userId, email, getUserName(context), base64Image, token);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error saving avatar", e);
            return false;
        }
    }

    public static void loadAvatar(Context context, ImageView imageView) {
        if (context == null || imageView == null) return;

        try {
            File localFile = new File(context.getFilesDir(), AVATAR_FILENAME);
            if (localFile.exists() && localFile.length() > 0) {
                Bitmap bitmap = BitmapFactory.decodeFile(localFile.getAbsolutePath());
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap);
                    return;
                }
            }
        } catch (Exception ignored) {}

        imageView.setImageResource(R.drawable.ic_nav_profile);
    }

    public static String getUserName(Context context) {
        if (context == null) return "Intra Seeker";
        SharedPreferences prefs = context.getSharedPreferences(PREF_PROFILE, Context.MODE_PRIVATE);
        return prefs.getString(KEY_USER_NAME, "Intra Seeker");
    }

    public static void saveUserName(Context context, String name, String userId, String email, String token) {
        if (context == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREF_PROFILE, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_USER_NAME, name).apply();

        syncProfileToSupabase(userId, email, name, null, token);
    }

    public static void syncProfileToSupabase(String userId, String email, String name, String base64Avatar, String token) {
        if (userId == null || userId.isEmpty()) return;

        try {
            JsonObject json = new JsonObject();
            json.addProperty("id", userId);
            if (email != null && !email.isEmpty()) {
                json.addProperty("email", email);
            }
            if (name != null && !name.isEmpty()) {
                json.addProperty("name", name);
            }
            if (base64Avatar != null && !base64Avatar.isEmpty()) {
                json.addProperty("avatar_base64", base64Avatar);
            }

            RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json; charset=utf-8"));
            Request request = new Request.Builder()
                    .url(SupabaseConfig.REST_URL + "profiles")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer " + (token != null ? token : SupabaseConfig.SUPABASE_ANON_KEY))
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(body)
                    .build();

            SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, java.io.IOException e) {
                    Log.e(TAG, "Failed to sync profile to Supabase: " + e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) {
                    Log.i(TAG, "Supabase profile sync response code: " + response.code());
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error in syncProfileToSupabase", e);
        }
    }
}
