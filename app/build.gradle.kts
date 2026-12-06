import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing comes from environment variables (CI secrets or your shell), never from the repo.
val keystorePath: String? = System.getenv("CHOICKY_KEYSTORE")

android {
    namespace = "com.choicky.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.choicky.app"
        minSdk = 26
        targetSdk = 36
        // CI passes the run number so every published APK can update the last one.
        versionCode = System.getenv("CHOICKY_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "0.3.0"
        // The social server this build talks to (CHOICKY_API_URL, or the CHOICKY_API_URL
        // repository variable in CI). Empty means none: people can still enter one in Settings.
        val apiUrl = System.getenv("CHOICKY_API_URL").orEmpty().trim().trimEnd('/')
        buildConfigField("String", "SOCIAL_API_URL", "\"$apiUrl\"")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("CHOICKY_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CHOICKY_KEY_ALIAS")
                keyPassword = System.getenv("CHOICKY_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.haze)
}
