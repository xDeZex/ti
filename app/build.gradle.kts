plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

val release = providers.gradleProperty("versionCode").map(String::toInt).orElse(1)

android {
    namespace = "orrery.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.xdezex.orrery"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = release.get()
        versionName = "0.${release.get()}"
        manifestPlaceholders["appName"] = "Orrery"
    }

    signingConfigs {
        // Without these the release build stops at validateSigningRelease.
        create("release") {
            storeFile = System.getenv("SIGNING_KEYSTORE_FILE")?.let(::file)
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            manifestPlaceholders["appName"] = "Orrery dev"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.maxHeapSize = "1g" }
    }
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    compilerOptions { allWarningsAsErrors = true }
}

// Roborazzi does not name the goldens as an input, so a kept result would pass for goldens that changed since.
tasks.withType<Test>().configureEach {
    inputs.dir("src/test/screens").withPropertyName("goldens").withPathSensitivity(PathSensitivity.NAME_ONLY)
}

roborazzi { outputDir = layout.buildDirectory.dir("outputs/roborazzi") }

dependencies {
    implementation(project(":combat"))
    implementation(project(":galaxy"))
    implementation(project(":store"))
    implementation(project(":sync"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.coroutines.android)
    implementation(libs.serialization.json)
    implementation(libs.qrcodegen)

    testImplementation(project(":testkit"))
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit)
    testImplementation(libs.okio.fakefilesystem)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.zxing.core)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
