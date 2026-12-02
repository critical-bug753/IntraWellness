# Intra Wellness

Intra is a native Android wellness companion built in **Java**. It brings daily emotional check-ins, AI-guided recommendations, short in-app practices, and music listening into one app.

> This is an actively developed project. Some integrations—especially online music playback and AI recommendations—depend on external services, valid credentials, network availability, and their platform policies.

## What’s inside

- **Daily check-ins** for mood and wellness metrics, with AI-generated insights from a Supabase Edge Function.
- **Practice activities** for breathing, grounding, hydration, focus, energy, and general wellness.
- **Music experience** with YouTube search/playback UI and support for the app’s local music library.
- **Authentication and navigation** built around the app’s current Clerk integration.
- **Android UI** using Material Components, RecyclerView, Glide, and app-specific themes and motion.

## Tech stack

- Java 17 and Kotlin (Android application)
- Android Gradle Plugin and Android SDK 35
- Minimum Android API 21
- Supabase Edge Functions (Deno / TypeScript)
- Clerk authentication
- OkHttp, Gson, Glide, AndroidX, and Material Components

## Open in Android Studio

1. Clone the repository and open its root folder in Android Studio.
2. Install the Android SDK Platform 35 and the Android build tools requested by Android Studio.
3. Create a root-level `local-secrets.properties` file for local-only client configuration:

   ```properties
   YOUTUBE_API_KEY=your_restricted_youtube_data_api_key
   SUPABASE_ANON_KEY=your_supabase_anon_or_publishable_key
   CLERK_PUBLISHABLE_KEY=your_clerk_publishable_key
   ```

4. Never commit secret keys or service-role credentials. The values above are public client keys and can be extracted from the APK.
5. Sync Gradle, select the `app` configuration, and run on an emulator or connected Android device.

The app reads `YOUTUBE_API_KEY` from `local-secrets.properties` at build time. Because a key included in an Android app can be extracted from its APK, restrict it in Google Cloud to the required API and appropriate application usage limits. Do not put Gemini keys, Supabase service-role keys, or other server secrets in the Android app.

## Build from the command line

From the repository root on Windows:

```powershell
.\gradlew.bat assembleDebug
```

The debug APK is written under `app/build/outputs/apk/debug/`.

## Download and install the debug APK

Download the current debug build from the repository:

[Download IntraWellness debug APK](https://github.com/critical-bug753/IntraWellness/raw/refs/heads/main/downloads/IntraWellness-debug.apk)

To install it on an Android phone:

1. Download `IntraWellness-debug.apk` to the phone.
2. Open the downloaded file from the notification or the phone's Downloads folder.
3. If Android asks, allow your browser or file manager to **Install unknown apps**. This permission is only for the app you selected; Android may show the confirmation under **Settings → Apps → Special app access → Install unknown apps**.
4. Return to the APK and tap **Install**. Open IntraWellness when installation finishes.
5. Sign in with an account configured for the app. Grant microphone permission when testing Mira voice calls.

To install from a computer with Android Platform Tools, connect a phone with USB debugging enabled, then run these commands from the repository root in PowerShell:

```powershell
adb devices
adb install -r downloads/IntraWellness-debug.apk
```

The APK is a debug build signed with a development certificate. Android may require uninstalling a separately installed release build first if it was signed with a different key; uninstalling removes that app's local data. AI chat, recommendations, check-ins, and Mira voice calls also require the protected Supabase functions and their server-side secrets to be configured and deployed as described below.

To install on a connected device:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## AI endpoint setup

See [Protected AI services](#protected-ai-services) below for the required server-side secrets, Clerk allowlist, rate limit migration, and function deployment steps.

## Repository layout

```text
app/src/main/java/com/intra/wellness/   Java activities, models, networking, music, and utilities
app/src/main/res/                       Android layouts, drawables, themes, and other resources
app/src/main/AndroidManifest.xml        App components and Android permissions
supabase/functions/                     Supabase Edge Functions
```

## Credential and privacy notes

- `local-secrets.properties`, `.env*`, `local.properties`, signing keys, build output, IDE state, local crash logs, and rollback snapshots are excluded by `.gitignore`.
- Only use public/client keys in the Android client. Keep Gemini and Supabase privileged keys in Supabase’s server-side secret store.
- If a credential was ever committed or shared, rotate it with its provider; adding it to `.gitignore` does not remove it from Git history.

## Protected AI services

The Android app contains only public client configuration (Supabase anon/publishable key, Clerk publishable key, and YouTube Data API key). These values can be extracted from an APK. Restrict the YouTube key to the required API and Android package/signing certificate. Never put Gemini, Supabase service-role, Clerk secret, or provider secret keys in Android code, Gradle BuildConfig, or public-prefixed environment variables.

Set server-side Edge Function secrets with the Supabase CLI. Replace the placeholders with values from your own project; do not commit them:

```sh
supabase secrets set GEMINI_API_KEY=your_gemini_api_key
supabase secrets set SUPABASE_SERVICE_ROLE_KEY=your_project_service_role_key
supabase secrets set CLERK_ISSUER=https://your-clerk-domain.clerk.accounts.dev
supabase secrets set CLERK_JWKS_URL=https://your-clerk-domain.clerk.accounts.dev/.well-known/jwks.json
supabase secrets set ALLOWED_USERS=user_id_or_email,user_id_or_email
```

`ALLOWED_USERS` is a comma-separated list of Clerk user IDs or verified email claims. Empty/missing configuration denies everyone. Confirm the issuer and JWKS URL from Clerk. Apply the database-backed request limiter using `supabase db push`.

Deploy the protected functions and replacement voice relay:

```sh
supabase functions deploy chat-guide
supabase functions deploy ai-mood-recommender
supabase functions deploy ai-music-suggester
supabase functions deploy voice-ai-relay
supabase functions deploy voice-session-token
```

Deploying `voice-session-token` replaces its previous behavior with `410 Gone`. Mira now connects through `voice-ai-relay`; the Android app no longer opens Gemini's WebSocket directly. Configure Clerk as a trusted third-party provider in Supabase for PostgREST calls made by the mood recommender. `.env.example` lists placeholders only and is not consumed by the Android build. Changing source visibility does not change the deployed app's visibility.

## License

No license has been added yet. All rights remain with the project owner unless a license is added.
