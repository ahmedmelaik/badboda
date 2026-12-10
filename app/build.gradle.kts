plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

android {
    namespace = "com.melaik.badboda"
    compileSdk = 37

    defaultConfig {
        // separate id while the new player is being built, so it installs next to the old app
        applicationId = "com.melaik.badboda.player"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("badboda") {
            storeFile = rootProject.file("signing/badboda.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "badboda123"
            keyAlias = System.getenv("KEY_ALIAS") ?: "badboda"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "badboda123"
        }
    }

    // one APK per CPU type: the AI runtime is large, so a universal APK would carry it four times
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        // compressed native libraries keep the download small
        jniLibs.useLegacyPackaging = true
    }

    androidResources {
        // the AI models are memory-mapped straight from the APK
        noCompress += "onnx"
    }

    lint {
        // the lint pass at release time runs out of memory on the build machine
        checkReleaseBuilds = false
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("badboda")
        }
        debug {
            signingConfig = signingConfigs.getByName("badboda")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.splashscreen)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.hls)
    implementation(libs.media3.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.coroutines)
    implementation(libs.coil.network)
    implementation(libs.media3.transformer)
    implementation(libs.compose.google.fonts)
    implementation(libs.onnxruntime.android)
    // FFmpeg audio decoders (DTS, TrueHD, AC3...), built in CI from Media3 + LGPL FFmpeg
    implementation(libs.media3.decoder)
    if (file("libs/media3-decoder-ffmpeg.aar").exists()) {
        implementation(files("libs/media3-decoder-ffmpeg.aar"))
    }
    implementation(libs.media3.effect)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.serialization.json)
    implementation(libs.accompanist.permissions)
    implementation(libs.appcompat)
    // Chromecast (Google Play services) and the "choose a TV" button
    implementation("com.google.android.gms:play-services-cast-framework:21.5.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    // reading and writing song tags (LGPL library, used unmodified)
    implementation("net.jthink:jaudiotagger:3.0.1")
}
