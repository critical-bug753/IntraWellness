import java.util.Properties

val localSecrets = Properties()
val localSecretsFile = rootProject.file("local-secrets.properties")
if (localSecretsFile.exists()) {
    localSecretsFile.inputStream().use(localSecrets::load)
}
val youtubeApiKey = localSecrets.getProperty("YOUTUBE_API_KEY", "").trim()
val supabaseAnonKey = localSecrets.getProperty("SUPABASE_ANON_KEY", "").trim()
val clerkPublishableKey = localSecrets.getProperty("CLERK_PUBLISHABLE_KEY", "").trim()
fun escapeBuildConfigString(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")
val escapedYoutubeApiKey = escapeBuildConfigString(youtubeApiKey)
val escapedSupabaseAnonKey = escapeBuildConfigString(supabaseAnonKey)
val escapedClerkPublishableKey = escapeBuildConfigString(clerkPublishableKey)

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.intra.wellness"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.intra.wellness"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "YOUTUBE_API_KEY", "\"$escapedYoutubeApiKey\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$escapedSupabaseAnonKey\"")
        buildConfigField("String", "CLERK_PUBLISHABLE_KEY", "\"$escapedClerkPublishableKey\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.gms:play-services-ads:25.5.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.2")
    implementation("com.clerk:clerk-android-api:1.1.11")

    // Pure Java Networking & JSON
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // Image loading for thumbnails
    implementation("com.github.bumptech.glide:glide:4.16.0")
    annotationProcessor("com.github.bumptech.glide:compiler:4.16.0")
}
