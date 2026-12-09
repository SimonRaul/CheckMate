import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// ---------------------------------------------------------------------------
// Secrets: load the local .env file (git-ignored) at build time.
// The key is never written in source code: it is injected into BuildConfig.
// Lookup order: .env file -> real environment variable (e.g. CI) -> default.
// ---------------------------------------------------------------------------
val envFile = rootProject.file(".env")
val envProps = Properties().apply {
    if (envFile.exists()) envFile.inputStream().use { load(it) } // KEY=VALUE is .properties-compatible
}

fun env(key: String, default: String = ""): String =
    (envProps.getProperty(key) ?: System.getenv(key) ?: default)
        .trim()
        .removeSurrounding("\"")
        .removeSurrounding("'")

/** Quote a value as a Java string literal for buildConfigField. */
fun javaString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

if (env("GEMINI_API_KEY").isEmpty()) {
    logger.warn("CheckMate: GEMINI_API_KEY is not set. Copy .env.example to .env and add your key. Scanning will be disabled; manual entry still works.")
}

android {
    namespace = "com.checkmate"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.checkmate"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "GEMINI_API_KEY", javaString(env("GEMINI_API_KEY")))
        buildConfigField("String", "GEMINI_MODEL", javaString(env("GEMINI_MODEL", "gemini-3.5-flash")))
        buildConfigField("String", "GEMINI_FALLBACK_MODEL", javaString(env("GEMINI_FALLBACK_MODEL", "gemini-3.1-flash-lite")))
    }

    buildTypes {
        release {
            // Lab/demo only: sign with the local debug key so the R8-optimised APK can be
            // installed on a device. A Play Store release would use its own keystore.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.all {
            // Opt-in live Gemini test: ./gradlew testDebugUnitTest -Pcheckmate.live=true --tests '*GeminiLiveTest*'
            it.systemProperty("checkmate.live", providers.gradleProperty("checkmate.live").getOrElse("false"))
            it.systemProperty("checkmate.model", providers.gradleProperty("checkmate.model").getOrElse(""))
            // L10N-1: money and dates follow the default locale; pin it so JVM tests don't
            // depend on the machine's language. Tests that check Romanian pass a Locale.
            it.systemProperty("user.language", "en")
            it.systemProperty("user.country", "US")
        }
    }
}

// Room schema JSON is also an androidTest asset, so MigrationTestHelper can build old versions.
android.sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")

ksp {
    // Room exports the schema as JSON (documents the database for the lab report).
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Session (signed-in user) and small UI preferences
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.core.splashscreen)

    // Hilt (dependency injection)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Networking (Gemini REST API)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    // Camera & images
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.coil.compose)

    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)

    // Instrumented tests
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
