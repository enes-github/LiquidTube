import java.time.Duration

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.enes.innertube"
    compileSdk = 35

    defaultConfig {
        minSdk = 31
    }
    buildTypes { debug { enableUnitTestCoverage = true } } // test-only: JaCoCo report for unit tests
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // Health checks talk to the real YouTube Music: let them print why they failed.
    testOptions.unitTests.all {
        it.testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
        // test-only: a hung test (a request that never answers) stops the run instead of stalling it
        it.timeout.set(Duration.ofMinutes(10))
        // HealthCheckTest calls the real YouTube Music: only with -Pinnertube.liveTests=true (health.yml passes it).
        it.systemProperty("innertube.liveTests", providers.gradleProperty("innertube.liveTests").getOrElse("false"))
    }
}

dependencies {
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
