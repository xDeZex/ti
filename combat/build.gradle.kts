plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":catalog"))
    testImplementation(libs.kotlin.test.junit)
}
