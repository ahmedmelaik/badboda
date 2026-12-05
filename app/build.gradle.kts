plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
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
}
