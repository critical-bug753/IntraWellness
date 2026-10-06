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

- Java 17 (Android application; no Kotlin source)
- Android Gradle Plugin and Android SDK 35
- Minimum Android API 21
- Supabase Edge Functions (Deno / TypeScript)
- Clerk authentication
- OkHttp, Gson, Glide, AndroidX, and Material Components

## Open in Android Studio

1. Clone this private repository and open its root folder in Android Studio.
2. Install the Android SDK Platform 35 and the Android build tools requested by Android Studio.
3. Create a root-level `local-secrets.properties` file for local-only build credentials. For YouTube search, add:

   ```properties
   YOUTUBE_API_KEY=your_google_api_key
   ```

4. Add any required Clerk/Supabase client configuration using the project’s expected local configuration. Never commit secret keys or service-role credentials.
5. Sync Gradle, select the `app` configuration, and run on an emulator or connected Android device.

The app reads `YOUTUBE_API_KEY` from `local-secrets.properties` at build time. Because a key included in an Android app can be extracted from its APK, restrict it in Google Cloud to the required API and appropriate application usage limits. Do not put Gemini keys, Supabase service-role keys, or other server secrets in the Android app.

## Build from the command line

From the repository root on Windows:

```powershell
.\gradlew.bat assembleDebug
```

The debug APK is written under `app/build/outputs/apk/debug/`.

To install on a connected device:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Supabase Edge Function

The AI recommender lives in `supabase/functions/ai-mood-recommender`. Configure its Gemini key as a **Supabase Edge Function secret**, not in Android resources or source control:

```bash
supabase secrets set GEMINI_API_KEY=your_gemini_api_key --project-ref YOUR_SUPABASE_PROJECT_ID
supabase functions deploy ai-mood-recommender --project-ref YOUR_SUPABASE_PROJECT_ID
```

You can verify the configured secret names with:

```bash
supabase secrets list --project-ref YOUR_SUPABASE_PROJECT_ID
```

Supabase displays secret names and metadata, not the secret values. Keep credentials out of terminal transcripts and repository files.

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

## License

No license has been added yet. All rights remain with the project owner unless a license is added.
