import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

// Declared once here so that every module gets the same Kotlin; AGP would otherwise bring its own.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
}

val jdk = libs.versions.jdk.get().toInt()

// `-Psoak` turns on the long seeded runs and the timings (docs/dev-environment.md). An input, so that a kept result of
// an ordinary run does not stand in for one.
val soak = providers.gradleProperty("soak")
subprojects {
    tasks.withType<Test>().configureEach {
        if (soak.isPresent) {
            systemProperty("soak", "true")
            testLogging.showStandardStreams = true
        }
    }
}

// The JVM modules run on Android too. Against JDK 21 they could call what older Android versions lack.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinJvmProjectExtension> {
            jvmToolchain(jdk)
            compilerOptions {
                allWarningsAsErrors = true
                jvmTarget = JvmTarget.JVM_17
                freeCompilerArgs.add("-Xjdk-release=17")
            }
        }
        tasks.withType<JavaCompile>().configureEach { options.release = 17 }
        tasks.withType<Test>().configureEach { maxHeapSize = "1g" }
    }
}
