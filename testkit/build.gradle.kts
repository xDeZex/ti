plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":game"))
    api(project(":store"))
    testImplementation(libs.kotlin.test.junit)
}
