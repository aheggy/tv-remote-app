import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Google Play upload key. Where it is and its passwords live in android/keystore.properties,
// which stays on this computer only (.gitignore). See android/keystore.properties.example.
// Without that file the release build still works, it just isn't signed.
val signingFile = rootProject.file("keystore.properties")
val signing = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use { load(it) }
}

android {
    namespace = "com.aheggy.tvremote"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.aheggy.tvremote"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (signingFile.exists()) {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Sign with the upload key when keystore.properties exists.
            if (signingFile.exists()) signingConfig = signingConfigs.getByName("release")
            // R8 shrinks the release build. It must cover the whole app: the template's
            // packageScope (only androidx/kotlin/kotlinx) made the app crash on start
            // (IllegalAccessError in kotlin.sequences, see LESSONS.md).
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose) // ViewModel for screen state
    implementation(libs.okhttp)                               // WebSockets to the TV
    implementation(libs.androidx.datastore.preferences)      // saved TVs on the phone
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}