plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// GitHub supplies these; a build on your own computer falls back to version 1 and its local debug key.
val build = providers.environmentVariable("STRATA_BUILD").orNull?.toInt()
val keyFile = providers.environmentVariable("STRATA_KEYSTORE").orNull

android {
    namespace = "app.strata.launcher"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.strata.launcher"
        minSdk = 26
        targetSdk = 36
        // 1 is the hand-made 1.0.0 release, so automatic builds always install over it.
        versionCode = 1 + (build ?: 0)
        versionName = "1.1.${build ?: 0}"
    }
    if (keyFile != null) signingConfigs.getByName("debug").storeFile = file(keyFile)
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with a debug-type key so it can be sideloaded; replace before publishing to a store.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxHeapSize = "3g" }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    // Lets Android compile the code paths in baseline-prof.txt ahead of time, for a sideloaded APK too.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
