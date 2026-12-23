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

// The JVM modules run on Android too. Against JDK 21 they could call what older Android versions lack.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinJvmProjectExtension> {
            compilerOptions {
                jvmTarget = JvmTarget.JVM_17
                freeCompilerArgs.add("-Xjdk-release=17")
            }
        }
        tasks.withType<JavaCompile>().configureEach { options.release = 17 }
    }
}
