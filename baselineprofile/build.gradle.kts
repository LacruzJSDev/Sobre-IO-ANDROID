// Baseline profile of the Android app (plan de rendimiento, phase 4.1). Two instrumented tests that run on a device or
// emulator with the local Supabase stack and the demo data (README, "Perfil de arranque"):
//   ./gradlew :app:generateReleaseBaselineProfile   writes app/src/release/generated/baselineProfiles/*.txt (committed)
//   ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest   cold start with and without the profile
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "dev.lacruzjs.sobreio.baselineprofile"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The local stack runs on an emulator, not a real phone: the numbers compare one build with another
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }

    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
