plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.sifi11.materialisland"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // From when this was Material Island. Changing it would make a separate app that can't update the installed one.
        applicationId = "dev.sifi11.materialisland"
        // Material You dynamic color requires Android 12 (API 31).
        minSdk = 31
        targetSdk = 36
        // The release workflow passes these from the git tag and run number.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Every release must be signed with the same key, or Android refuses to install it over the
        // last one. The key is kept in the repo (signing/release.p12) so every build uses it; the
        // RELEASE_KEYSTORE* environment variables can point at a different key instead.
        create("release") {
            storeFile = System.getenv("RELEASE_KEYSTORE")?.let(::file) ?: rootProject.file("signing/release.p12")
            storeType = "pkcs12"
            storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD") ?: "material-island"
            keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "material-island"
            keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD") ?: "material-island"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.savedstate.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.dither)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
