plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

val ktor = "3.6.2"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// The shared game and social model, and its tests, compiled from core/.
sourceSets {
    main { kotlin.srcDir("../core/src/main/kotlin") }
    test {
        kotlin.srcDir("../core/src/test/kotlin")
        // The app's networking and state code (pure JVM), driven against a live server in ClientContractTest.
        kotlin.srcDir("../app/src/main/java/com/choicky/app/net")
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation("io.ktor:ktor-server-core:$ktor")
    implementation("io.ktor:ktor-server-cio:$ktor")
    implementation("io.ktor:ktor-server-content-negotiation:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktor")
    implementation("io.ktor:ktor-server-status-pages:$ktor")
    implementation("io.ktor:ktor-server-rate-limit:$ktor")
    implementation("io.ktor:ktor-server-forwarded-header:$ktor")
    implementation("io.ktor:ktor-server-call-logging:$ktor")
    implementation("io.ktor:ktor-server-partial-content:$ktor")
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("ch.qos.logback:logback-classic:1.6.8")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:$ktor")
    testImplementation("io.ktor:ktor-client-content-negotiation:$ktor")
}

application {
    mainClass.set("com.choicky.server.MainKt")
}

tasks.test {
    useJUnitPlatform()
    // Server tests need a real Postgres: TEST_DATABASE_URL=postgresql://user:pass@host:port/db
    environment("TEST_DATABASE_URL", System.getenv("TEST_DATABASE_URL") ?: "")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
