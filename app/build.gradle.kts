plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.circadia.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.circadia.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            // Preencha via gradle.properties / CI para gerar APK/AAB assinado:
            // CIRCADIA_STORE_FILE, CIRCADIA_STORE_PASSWORD, CIRCADIA_KEY_ALIAS, CIRCADIA_KEY_PASSWORD
            val storePath = System.getenv("CIRCADIA_STORE_FILE")
                ?: project.findProperty("CIRCADIA_STORE_FILE") as String?
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = (System.getenv("CIRCADIA_STORE_PASSWORD") ?: project.findProperty("CIRCADIA_STORE_PASSWORD")) as String?
                keyAlias = (System.getenv("CIRCADIA_KEY_ALIAS") ?: project.findProperty("CIRCADIA_KEY_ALIAS")) as String?
                keyPassword = (System.getenv("CIRCADIA_KEY_PASSWORD") ?: project.findProperty("CIRCADIA_KEY_PASSWORD")) as String?
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }
        debug {
            applicationIdSuffix = ".debug"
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
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
}
