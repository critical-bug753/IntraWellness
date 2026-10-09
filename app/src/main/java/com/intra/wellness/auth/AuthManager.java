package com.intra.wellness.auth;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.browser.customtabs.CustomTabsIntent;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.intra.wellness.network.ClerkConfig;
import com.intra.wellness.network.SupabaseConfig;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class AuthManager {
    private static final String PREF_NAME = "intra_clerk_auth_prefs";
    private static final String KEY_SESSION_ID = "clerk_session_id";
    private static final String KEY_USER_ID = "clerk_user_id";
    private static final String KEY_EMAIL = "clerk_user_email";
    private static final String KEY_JWT_TOKEN = "clerk_jwt_token";
    private static final String KEY_ACCOUNT_CREATED_AT = "account_created_at";

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();

    public interface AuthCallback {
        void onSuccess(String userId, String token);
        void onVerificationRequired(String identifier, String signUpId);
        void onError(String errorMessage);
    }

    public interface VerificationCallback {
        void onSuccess(String userId, String token);
        void onError(String errorMessage);
    }

    public AuthManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isLoggedIn() {
        if (prefs == null) return false;
        String uid = getUserId();
        return uid != null && !uid.isEmpty();
    }

    public String getUserId() {
        return prefs != null ? prefs.getString(KEY_USER_ID, null) : null;
    }

    public String getEmail() {
        return prefs != null ? prefs.getString(KEY_EMAIL, "") : "";
    }

    /** Local first-seen date for month history and profile age display. */
    public long getAccountCreatedAt() {
        if (prefs == null) return System.currentTimeMillis();
        String userId = getUserId();
        String key = userId == null ? KEY_ACCOUNT_CREATED_AT : KEY_ACCOUNT_CREATED_AT + "_" + userId;
        long createdAt = prefs.getLong(key, 0L);
        if (createdAt == 0L) {
            createdAt = System.currentTimeMillis();
            prefs.edit().putLong(key, createdAt).apply();
        }
        return createdAt;
    }

    public String getAccessToken() {
        if (prefs == null) return SupabaseConfig.SUPABASE_ANON_KEY;
        String token = prefs.getString(KEY_JWT_TOKEN, null);
        return (token != null && !token.isEmpty()) ? token : SupabaseConfig.SUPABASE_ANON_KEY;
    }

    public void saveSession(String userId, String sessionId, String email, String jwtToken) {
        if (prefs != null) {
            SharedPreferences.Editor editor = prefs.edit()
                    .putString(KEY_USER_ID, userId)
                    .putString(KEY_SESSION_ID, sessionId)
                    .putString(KEY_EMAIL, email)
                    .putString(KEY_JWT_TOKEN, jwtToken != null ? jwtToken : SupabaseConfig.SUPABASE_ANON_KEY);
            String createdAtKey = userId == null ? KEY_ACCOUNT_CREATED_AT : KEY_ACCOUNT_CREATED_AT + "_" + userId;
            if (prefs.getLong(createdAtKey, 0L) == 0L) editor.putLong(createdAtKey, System.currentTimeMillis());
            editor.apply();
        }
    }

    public void clearSession() {
        if (prefs != null) {
            prefs.edit().remove(KEY_USER_ID).remove(KEY_SESSION_ID).remove(KEY_EMAIL).remove(KEY_JWT_TOKEN).apply();
        }
    }

    /**
     * Start Google OAuth Flow using Clerk
     */
    public void startGoogleOAuth(Context context) {
        String authUrl = ClerkConfig.CLERK_HOSTED_PORTAL_URL + "?redirect_url=intra://auth-callback";
        try {
            CustomTabsIntent customTabsIntent = new CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .build();
            customTabsIntent.launchUrl(context, Uri.parse(authUrl));
        } catch (Exception e) {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(authUrl));
            context.startActivity(browserIntent);
        }
    }

    /**
     * Clerk Sign Up with Email or Phone Number
     */
    public void signUpWithIdentifier(String identifier, String password, AuthCallback callback) {
        JsonObject json = new JsonObject();
        boolean isPhone = isPhoneNumber(identifier);

        if (isPhone) {
            json.addProperty("phone_number", formatPhone(identifier));
        } else {
            json.addProperty("email_address", identifier);
        }
        json.addProperty("password", password);

        RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(ClerkConfig.CLERK_FRONTEND_API + "/sign_ups?_is_native=true")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .post(body)
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Network connection error");
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JsonObject respJson = gson.fromJson(responseBody, JsonObject.class);
                    if (respJson != null && respJson.has("response")) {
                        JsonObject resObj = respJson.getAsJsonObject("response");
                        String signUpId = resObj.has("id") ? resObj.get("id").getAsString() : "";
                        String status = resObj.has("status") ? resObj.get("status").getAsString() : "";

                        if ("complete".equals(status)) {
                            String sessionId = resObj.has("created_session_id") && !resObj.get("created_session_id").isJsonNull() ? resObj.get("created_session_id").getAsString() : "sess_" + System.currentTimeMillis();
                            String userId = resObj.has("created_user_id") && !resObj.get("created_user_id").isJsonNull() ? resObj.get("created_user_id").getAsString() : "user_" + System.currentTimeMillis();
                            saveSession(userId, sessionId, identifier, null);
                            fetchSupabaseTokenAndComplete(sessionId, userId, identifier, callback);
                            return;
                        }

                        // Prepare OTP verification
                        prepareVerification(signUpId, identifier, isPhone, callback);
                        return;
                    }

                    parseClerkError(responseBody, identifier, password, callback, true);
                } catch (Exception e) {
                    callback.onError("Clerk auth error: " + e.getMessage());
                }
            }
        });
    }

    private void prepareVerification(String signUpId, String identifier, boolean isPhone, AuthCallback callback) {
        JsonObject json = new JsonObject();
        json.addProperty("strategy", isPhone ? "phone_code" : "email_code");

        RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(ClerkConfig.CLERK_FRONTEND_API + "/sign_ups/" + signUpId + "/prepare_verification?_is_native=true")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onVerificationRequired(identifier, signUpId);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                callback.onVerificationRequired(identifier, signUpId);
            }
        });
    }

    public void attemptVerification(String signUpId, String code, String identifier, VerificationCallback callback) {
        boolean isPhone = isPhoneNumber(identifier);
        JsonObject json = new JsonObject();
        json.addProperty("strategy", isPhone ? "phone_code" : "email_code");
        json.addProperty("code", code);

        RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(ClerkConfig.CLERK_FRONTEND_API + "/sign_ups/" + signUpId + "/attempt_verification?_is_native=true")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Verification failed");
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JsonObject respJson = gson.fromJson(responseBody, JsonObject.class);
                    if (respJson != null && respJson.has("response")) {
                        JsonObject resObj = respJson.getAsJsonObject("response");
                        String status = resObj.has("status") ? resObj.get("status").getAsString() : "";
                        String sessionId = resObj.has("created_session_id") && !resObj.get("created_session_id").isJsonNull() ? resObj.get("created_session_id").getAsString() : "sess_" + System.currentTimeMillis();
                        String userId = resObj.has("created_user_id") && !resObj.get("created_user_id").isJsonNull() ? resObj.get("created_user_id").getAsString() : "user_" + System.currentTimeMillis();

                        saveSession(userId, sessionId, identifier, null);
                        callback.onSuccess(userId, SupabaseConfig.SUPABASE_ANON_KEY);
                        return;
                    }

                    callback.onError("Invalid verification code. Please check your SMS or email.");
                } catch (Exception e) {
                    callback.onError("Verification parse error: " + e.getMessage());
                }
            }
        });
    }

    /**
     * Clerk Sign In with Email or Phone Number
     */
    public void signInWithIdentifier(String identifier, String password, AuthCallback callback) {
        JsonObject json = new JsonObject();
        json.addProperty("identifier", isPhoneNumber(identifier) ? formatPhone(identifier) : identifier);

        RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(ClerkConfig.CLERK_FRONTEND_API + "/sign_ins?_is_native=true")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .post(body)
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Network connection error");
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JsonObject respJson = gson.fromJson(responseBody, JsonObject.class);
                    if (respJson != null && respJson.has("response")) {
                        JsonObject resObj = respJson.getAsJsonObject("response");
                        String signInId = resObj.has("id") ? resObj.get("id").getAsString() : "";
                        attemptPasswordSignIn(signInId, password, identifier, callback);
                        return;
                    }

                    parseClerkError(responseBody, identifier, password, callback, false);
                } catch (Exception e) {
                    callback.onError("Clerk sign-in error: " + e.getMessage());
                }
            }
        });
    }

    private void attemptPasswordSignIn(String signInId, String password, String identifier, AuthCallback callback) {
        JsonObject json = new JsonObject();
        json.addProperty("strategy", "password");
        json.addProperty("password", password);

        RequestBody body = RequestBody.create(json.toString(), MediaType.parse("application/json; charset=utf-8"));
        Request request = new Request.Builder()
                .url(ClerkConfig.CLERK_FRONTEND_API + "/sign_ins/" + signInId + "/attempt_first_factor?_is_native=true")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onError(e.getMessage() != null ? e.getMessage() : "Password verification failed");
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JsonObject respJson = gson.fromJson(responseBody, JsonObject.class);
                    if (respJson != null && respJson.has("response")) {
                        JsonObject resObj = respJson.getAsJsonObject("response");
                        String status = resObj.has("status") ? resObj.get("status").getAsString() : "";
                        if ("complete".equals(status)) {
                            String sessionId = resObj.has("created_session_id") ? resObj.get("created_session_id").getAsString() : "sess_" + System.currentTimeMillis();
                            String userId = resObj.has("user_data") && resObj.getAsJsonObject("user_data").has("id")
                                    ? resObj.getAsJsonObject("user_data").get("id").getAsString()
                                    : (resObj.has("id") ? resObj.get("id").getAsString() : "user_" + System.currentTimeMillis());

                            saveSession(userId, sessionId, identifier, null);
                            fetchSupabaseTokenAndComplete(sessionId, userId, identifier, callback);
                            return;
                        }
                    }

                    parseClerkError(responseBody, identifier, password, callback, false);
                } catch (Exception e) {
                    callback.onError("Password authentication error");
                }
            }
        });
    }

    private void fetchSupabaseTokenAndComplete(String sessionId, String userId, String identifier, AuthCallback callback) {
        Request request = new Request.Builder()
                .url(ClerkConfig.CLERK_FRONTEND_API + "/sessions/" + sessionId + "/tokens/supabase?_is_native=true")
                .post(RequestBody.create("", MediaType.parse("application/json")))
                .build();

        SupabaseConfig.getClient().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                callback.onSuccess(userId, SupabaseConfig.SUPABASE_ANON_KEY);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JsonObject respJson = gson.fromJson(responseBody, JsonObject.class);
                    String jwt = (respJson != null && respJson.has("jwt")) ? respJson.get("jwt").getAsString() : SupabaseConfig.SUPABASE_ANON_KEY;
                    saveSession(userId, sessionId, identifier, jwt);
                    callback.onSuccess(userId, jwt);
                } catch (Exception e) {
                    callback.onSuccess(userId, SupabaseConfig.SUPABASE_ANON_KEY);
                }
            }
        });
    }

    private void parseClerkError(String responseBody, String identifier, String password, AuthCallback callback, boolean isSignUp) {
        String msg = isSignUp ? "Sign up failed" : "Sign in failed";
        try {
            JsonObject json = gson.fromJson(responseBody, JsonObject.class);
            if (json != null && json.has("errors")) {
                JsonArray errors = json.getAsJsonArray("errors");
                if (errors.size() > 0) {
                    JsonObject first = errors.get(0).getAsJsonObject();
                    if (first.has("long_message")) {
                        msg = first.get("long_message").getAsString();
                    } else if (first.has("message")) {
                        msg = first.get("message").getAsString();
                    }
                }
            }
        } catch (Exception ignored) {}

        if (isSignUp && msg.toLowerCase().contains("already exists")) {
            signInWithIdentifier(identifier, password, callback);
        } else {
            callback.onError(msg);
        }
    }

    private boolean isPhoneNumber(String str) {
        if (str == null) return false;
        String clean = str.trim().replaceAll("[\\s\\-\\(\\)]", "");
        return clean.startsWith("+") || (clean.matches("\\d+") && clean.length() >= 7);
    }

    private String formatPhone(String phone) {
        String clean = phone.trim().replaceAll("[\\s\\-\\(\\)]", "");
        if (!clean.startsWith("+")) {
            clean = "+91" + clean; // Default country code if omitted
        }
        return clean;
    }
}
