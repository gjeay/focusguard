plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Signing key comes from GitHub Actions (see .github/workflows/build.yml).
// Without it (local build), Gradle falls back to the default debug key.
val fgKeystore: String? = System.getenv("FG_KEYSTORE")
val fgKeystorePassword: String? = System.getenv("FG_KEYSTORE_PASSWORD")

android {
    namespace = "app.focusguard"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.focusguard"
        minSdk = 29
        targetSdk = 35
        // Each CI build gets a higher versionCode, so it installs over the previous one.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        // Stays 0.x: version 1.0 only when Guillaume decides it.
        versionName = "0.$versionCode"
    }

    signingConfigs {
        if (fgKeystore != null) {
            create("focusguard") {
                storeFile = file(fgKeystore!!)
                storeType = "pkcs12"
                storePassword = fgKeystorePassword
                keyAlias = "focusguard"
                keyPassword = fgKeystorePassword
            }
        }
    }

    buildTypes {
        debug {
            if (fgKeystore != null) signingConfig = signingConfigs.getByName("focusguard")
        }
        release {
            isMinifyEnabled = false
            if (fgKeystore != null) signingConfig = signingConfigs.getByName("focusguard")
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Local database for rules (and, from M4, usage time).
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
}
