// For the runners only: Google's mirror of Maven Central is asked first, because Central refuses shared addresses (429)
// and Gradle does not go on to the next repository after a refusal. What the mirror lacks still comes from Central.
beforeSettings {
    listOf(pluginManagement.repositories, dependencyResolutionManagement.repositories).forEach { repositories ->
        repositories.maven {
            name = "CentralMirror"
            setUrl("https://maven-central.storage-download.googleapis.com/maven2/")
            content {
                excludeGroupByRegex("com\\.android.*")
                excludeGroupByRegex("androidx.*")
            }
        }
    }
}
