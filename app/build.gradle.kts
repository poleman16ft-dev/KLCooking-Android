import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Optional settings live in local.properties (never committed):
//   kl.apiKey=AIza...            Google API key (Drive API) used to read shared recipes
//   kl.webBase=https://x.web.app/   address of the KL Cooking web version
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.klventures.klcooking"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.klventures.klcooking"
        minSdk = 26
        targetSdk = 36
        versionCode = 20
        versionName = "1.11.3"
        buildConfigField("String", "API_KEY", "\"${localProps.getProperty("kl.apiKey", "")}\"")
        buildConfigField("String", "WEB_BASE", "\"${localProps.getProperty("kl.webBase", "")}\"")
    }

    // The signing key is kept out of the public GitHub repo. With keystore/klcooking.jks present the app is signed with it
    // (stable SHA-1 for Google sign-in); without it the build falls back to Android's default debug key.
    val hasKlKey = rootProject.file("keystore/klcooking.jks").exists()
    signingConfigs {
        if (hasKlKey) create("kl") {
            storeFile = rootProject.file("keystore/klcooking.jks")
            storePassword = "klcooking"
            keyAlias = "klcooking"
            keyPassword = "klcooking"
        }
    }

    buildTypes {
        debug {
            if (hasKlKey) signingConfig = signingConfigs.getByName("kl")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sign with the project key unless you supply your own upload key in Play Console flow.
            if (hasKlKey) signingConfig = signingConfigs.getByName("kl")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions { unitTests.isReturnDefaultValues = true }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

// Google Play forbids self-updating apps, so the Play bundle drops the install permissions.
if (gradle.startParameter.taskNames.any { it.substringAfterLast(':').startsWith("bundle", ignoreCase = true) }) {
    android.sourceSets.getByName("release").manifest.srcFile("play-manifest.xml")
}
