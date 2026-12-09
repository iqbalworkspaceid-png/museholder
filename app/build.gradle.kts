plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.museholder.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.museholder.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "0.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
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

    composeOptions {
        // Harus cocok dengan Kotlin 1.9.23 (lihat build.gradle.kts).
        // "1.6.10" tidak ada di repo Google/Maven dan butuh Kotlin 2.0,
        // makanya build #2 gagal di compileDebugKotlin.
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.webkit:webkit:1.10.0")

    // Encrypted storage for session cookies (AES-256, device keystore backed).
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // HTTP client for the cookie-based Muse API calls.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Noise protocol (Noise_XX_25519_AESGCM_SHA256) for the Muse gateway.
    // Plain-Java implementation (MIT), on Maven Central, with its own
    // pure-Java Curve25519 fallback, so X25519 works on every API level
    // (Android's JCE only offers X25519 from API 31). Used only for the
    // Noise handshake + transport ciphers; protobuf framing is hand-rolled
    // in NoiseEnvelope.kt so no extra protobuf dependency is needed.
    implementation("com.github.auties00:noise-java:1.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
