plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.quizai"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.quizai"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.7.0"
        buildConfigField("String", "QUIZAI_API_URL", "\"${providers.gradleProperty("QUIZAI_API_URL").orNull ?: "https://quizai-analysis.mrshahraki021.workers.dev"}\"")
    }

    // Release signing only when a keystore is supplied; debug builds are unaffected.
    val keystore = System.getenv("QUIZAI_KEYSTORE")
    if (keystore != null) {
        val release = signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("QUIZAI_STORE_PASSWORD")
            keyAlias = System.getenv("QUIZAI_KEY_ALIAS")
            keyPassword = System.getenv("QUIZAI_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = release
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }



    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
