import java.time.Duration
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing key: kept outside the repo. Point LIQUIDTUBE_KEYSTORE (or the default
// path below) at a keystore.properties with storeFile / storePassword / keyAlias / keyPassword.
// Without it, release builds fall back to the debug key so anyone can still build.
val keystoreProps = Properties().apply {
    val path = System.getenv("LIQUIDTUBE_KEYSTORE") ?: "${rootDir.parentFile}/signing/keystore.properties"
    val f = file(path)
    if (f.exists()) f.inputStream().use { load(it) }
}

android {

    namespace = "com.enes.liquidtube"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.enes.liquidtube"
        minSdk = 31          // Android 12 — required for RenderEffect blur.
        targetSdk = 35
        versionCode = 20
        versionName = "0.8.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Debug builds install next to the real app instead of over it.
        debug {
            applicationIdSuffix = ".debug"
            enableUnitTestCoverage = true // test-only: JaCoCo report for unit tests
        }
        release {
            // Optimized (R8); Compose is far smoother in release than debug.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        compose = true
    }
    // test-only: Robolectric reads the merged manifest and resources (Compose UI tests need the test activity)
    testOptions.unitTests.isIncludeAndroidResources = true
}

// Frame time: let composables that take the innertube models (and read-only collections) skip when nothing changed.
composeCompiler {
    stabilityConfigurationFile = layout.projectDirectory.file("compose-stability.conf")
}

dependencies {
    implementation(project(":innertube"))

    implementation(libs.androidx.core.ktx)
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.work)
    implementation(libs.zxing.core)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.hls)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.cast)
    testImplementation(libs.junit)
    // test-only: Android classes (Bundle, Uri, Base64, SharedPreferences, org.json) in JVM unit tests
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    // test-only: Compose UI tests on Robolectric (ui-test-manifest adds the empty test activity to debug builds only)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(libs.junit)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")

    // QR sign-in for the web player (Google's scanner: no camera permission needed).
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.network.okhttp)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
}

// test-only: names the tests HangGuard reported hung, even ones whose JVM it had to halt
val qaHangDir = layout.buildDirectory.dir("test-hangs").get().asFile
val qaHangReport = tasks.register("qaHangReport") {
    doLast {
        qaHangDir.listFiles()?.sorted()?.forEach { logger.error("HUNG TEST: ${it.readLines().firstOrNull()} (stacks: $it)") }
    }
}

// test-only: let JaCoCo see classes loaded by Robolectric's sandbox class loader (coverage report only)
tasks.withType<Test>().configureEach {
    // test-only: `-Pqa.ignoreFailures` still writes the coverage report when a test fails
    ignoreFailures = providers.gradleProperty("qa.ignoreFailures").isPresent
    // test-only: each test class in a fresh JVM, one at a time. App singletons (players, sync loops, Compose state in
    // objects) outlive a Robolectric test; a later Compose test then never went idle in a long run. Sequential, so memory
    // stays as for one class.
    forkEvery = 1
    maxParallelForks = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    // test-only: a hang can't stall the run. Each test has HangGuard (qa/HangGuard.kt, `-Pqa.testTimeoutSec`); the
    // whole task is stopped after `-Pqa.testTaskTimeoutMin` minutes as a last resort.
    timeout.set(Duration.ofMinutes(providers.gradleProperty("qa.testTaskTimeoutMin").orNull?.toLongOrNull() ?: 30))
    providers.gradleProperty("qa.testTimeoutSec").orNull?.let { systemProperty("qa.testTimeoutSec", it) }
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // test-only: HangGuard writes build/test-hangs/<test>.txt; a JVM it had to halt loses its report (qaHangReport)
    doFirst { qaHangDir.deleteRecursively() }
    finalizedBy(qaHangReport)
    doFirst {
        extensions.findByType(org.gradle.testing.jacoco.plugins.JacocoTaskExtension::class.java)?.apply {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}
