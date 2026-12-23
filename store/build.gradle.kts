plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(libs.versions.jdk.get().toInt())
    compilerOptions { allWarningsAsErrors = true }
}

dependencies {
    api(project(":game"))
    api(libs.okio)
    implementation(libs.serialization.json)
    testImplementation(libs.okio.fakefilesystem)
    testImplementation(project(":testkit"))
    testImplementation(libs.kotlin.test.junit)
}

tasks.test { maxHeapSize = "1g" }
