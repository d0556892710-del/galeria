plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.galeria.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.galeria.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 26
        versionName = "4.13"
        // Every phone in use today is 64-bit ARM; leaving out the other chips keeps the app small.
        // (-Pabi=x86_64 builds a copy for the virtual phone used by the automatic test.)
        ndk { abiFilters += ((project.findProperty("abi") as String?) ?: "arm64-v8a") }
    }

    signingConfigs {
        getByName("debug") {
            // Fixed key so every new build installs over the previous one.
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    androidResources {
        generateLocaleConfig = false
        // The AI models are stored as-is so they can be copied out quickly.
        noCompress += listOf("onnx")
    }

    buildTypes {
        release {
            // Optimised build: R8 + no debug overhead. Debug builds of Compose run several times slower.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
        )
    }
    buildFeatures { compose = true }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.biometric)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    // On-device vision (bundled models, works offline): content search, Live Text, faces.
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // On-device AI models (Clean Up with LaMa).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    // Hebrew searches are translated on the phone for the meaning-based search.
    implementation("com.google.mlkit:translate:17.0.3")
    // Subject lift (touch and hold): Google's subject model, through Play services.
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    // Hebrew Live Text: Tesseract (Apache-2.0) with its best Hebrew and English models.
    implementation("cz.adaptech.tesseract4android:tesseract4android-openmp:4.9.0")
    implementation(libs.androidx.exifinterface)
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
}
