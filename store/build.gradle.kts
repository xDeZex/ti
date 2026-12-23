plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":game"))
    api(libs.okio)
    implementation(libs.serialization.json)
    testImplementation(libs.okio.fakefilesystem)
    testImplementation(project(":testkit"))
    testImplementation(libs.kotlin.test.junit)
}
