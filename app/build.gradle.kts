plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ketick.n6"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ketick.n6"
        minSdk = 33
        targetSdk = 35
        versionCode = 1
        versionName = "6.0.0"
    }

    // Kunci tetap supaya APK baru boleh "update" tanpa uninstall.
    signingConfigs {
        create("n6") {
            storeFile = file("n6.jks")
            storePassword = "nothing666"
            keyAlias = "n6"
            keyPassword = "nothing666"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("n6")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("n6")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
}
