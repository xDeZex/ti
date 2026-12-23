plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    compilerOptions { allWarningsAsErrors = true }
}

dependencies {
    api(project(":game"))
    api(project(":store"))
    testImplementation(libs.kotlin.test.junit)
}

tasks.test { maxHeapSize = "1g" }
