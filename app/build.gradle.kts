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
        versionName = "0.5.0"
        // The social server this build talks to (CHOICKY_API_URL, or the CHOICKY_API_URL
        // repository variable in CI). Empty means none, and the welcome screen says so.
        val apiUrl = System.getenv("CHOICKY_API_URL").orEmpty().trim().trimEnd('/')
        buildConfigField("String", "SOCIAL_API_URL", "\"$apiUrl\"")
        // Where in-app updates come from: this repository's GitHub releases.
        val repo = System.getenv("GITHUB_REPOSITORY") ?: "idkthejayarora-jpg/choicky"
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                // Two secrets are enough: a PKCS12 keystore uses one password for the store and its key,
                // and the alias defaults to "choicky". CHOICKY_KEY_ALIAS / CHOICKY_KEY_PASSWORD still override.
                val storePass = System.getenv("CHOICKY_KEYSTORE_PASSWORD")
                storePassword = storePass
                keyAlias = System.getenv("CHOICKY_KEY_ALIAS")?.ifBlank { null } ?: "choicky"
                keyPassword = System.getenv("CHOICKY_KEY_PASSWORD")?.ifBlank { null } ?: storePass
            }
        }
    }

    buildTypes {
        release {
            // Not minified yet: CI runs the full sign-up, match and chat test on the debug build only,
            // so the published release keeps the same code. Turn R8 back on once the release build
            // gets that test too.
            isMinifyEnabled = false
            isShrinkResources = false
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
    // The background check for matches, messages and plan changes while the app is closed.
    implementation(libs.androidx.work)
}
