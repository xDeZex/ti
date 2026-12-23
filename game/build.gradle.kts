plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":catalog"))
    implementation(libs.serialization.json)
    testImplementation(project(":testkit"))
    testImplementation(libs.kotlin.test.junit)
}
