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
        versionName = "0.8.0"
        // The social server this build talks to (CHOICKY_API_URL, or the CHOICKY_API_URL
        // repository variable in CI). Empty means none, and the welcome screen says so.
        val apiUrl = System.getenv("CHOICKY_API_URL").orEmpty().trim().trimEnd('/')
        buildConfigField("String", "SOCIAL_API_URL", "\"$apiUrl\"")
        // Shared plan links open in the app by their web address too. Without a server, a name that can't exist.
        manifestPlaceholders["siteHost"] = apiUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore(':').ifEmpty { "choicky.invalid" }
        // Where in-app updates come from: this repository's GitHub releases.
        val repo = System.getenv("GITHUB_REPOSITORY") ?: "idkthejayarora-jpg/choicky"
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")
        // Push notifications: the Firebase project's public client values, from CI variables. Empty means
        // none, and news waits for the app's own check. They identify the project; they aren't secrets.
        for (name in listOf("FCM_PROJECT_ID", "FCM_APP_ID", "FCM_API_KEY", "FCM_SENDER_ID")) {
            buildConfigField("String", name, "\"${System.getenv(name).orEmpty().trim()}\"")
        }
    }

    // One app, two ways to get it. "site" is the APK from the website, which updates itself from
    // GitHub releases. "play" is for Google Play, which updates it, and whose policy forbids an
    // app that updates itself: that copy has neither the updater nor the permission to install.
    flavorDimensions += "store"
    productFlavors {
        create("site") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATES", "true")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATES", "false")
        }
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
            // Optimised: without R8, Compose runs several times slower on a cheap phone.
            // CI's whole test runs on "smoke" below, which is this build in all but its name.
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("boolean", "TEST_HOOKS", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // Can be pointed at another server, and told to check for news now.
            buildConfigField("boolean", "TEST_HOOKS", "true")
        }
        // The release, optimised the same way and no more debuggable, that CI may point at the
        // server it starts for the test. Never published.
        create("smoke") {
            initWith(getByName("release"))
            applicationIdSuffix = ".smoke"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "TEST_HOOKS", "true")
        }
    }

    // Plain HTTP to the machine the emulator is on, as in debug builds.
    sourceSets.getByName("smoke").res.srcDir("src/debug/res")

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
    // The background check for matches, messages and plan changes while the app is closed.
    implementation(libs.androidx.work)
    // Hears that there's news as it happens. Messaging only: no analytics.
    implementation(libs.firebase.messaging)
}
