plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.stickerbook.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.stickerbook.app"
        minSdk = 29
        targetSdk = 35
        // Cloud builds pass BUILD_NUMBER so each new APK counts as an update.
        val build = System.getenv("BUILD_NUMBER")?.toIntOrNull()
        versionCode = if (build != null) 100 + build else 4
        versionName = if (build != null) "1.3.$build" else "1.3"
    }

    // Cloud builds sign with one fixed key (from GitHub secrets) so every new APK installs
    // over the last one. Without the key (e.g. Android Studio), the normal debug key is used.
    val keyFile = System.getenv("SIGNING_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    if (keyFile != null) {
        signingConfigs {
            create("fixed") {
                storeFile = keyFile
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (keyFile != null) signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    // previews of the widget and the Tasks app are drawn by a Robolectric test (see PreviewTest)
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    // Opt-in small build (./gradlew assembleDebug -Psmall): arm64 phones only, with code and
    // native libraries compressed inside the APK. Normal builds are unchanged.
    if (project.hasProperty("small")) {
        defaultConfig { ndk { abiFilters += "arm64-v8a" } }
        packaging {
            jniLibs.useLegacyPackaging = true
            dex.useLegacyPackaging = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Home screen widget
    implementation("androidx.glance:glance-appwidget:1.1.1")
    // each widget's own small state (which list the Tasks widget shows)
    implementation("androidx.datastore:datastore-preferences-core:1.0.0")

    // On-device background removal (Google ML Kit, free)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    implementation("com.google.android.gms:play-services-base:18.5.0")
    // On-device automatic tags (bundled model, works offline)
    implementation("com.google.mlkit:image-labeling:17.0.9")
    // Reads printed words on a shared photo, English and Hindi (bundled models, works offline)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    // Listening, and a summary of what was said, both on the phone itself (not every phone has them)
    implementation("com.google.mlkit:genai-speech-recognition:1.0.0-beta1")
    implementation("com.google.mlkit:genai-prompt:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    // presses the app's real screens in tests
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
