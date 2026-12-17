pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// RemoteCompose is built from an androidx checkout and published to a local Maven repository. Its path is
// `androidx.repo` in local.properties, or the ANDROIDX_REPO environment variable.
val localProperties =
    java.util.Properties().apply {
        val file = rootDir.resolve("local.properties")
        if (file.isFile) file.inputStream().use { load(it) }
    }
val androidxRepo: String? = localProperties.getProperty("androidx.repo") ?: System.getenv("ANDROIDX_REPO")

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        if (androidxRepo != null) {
            exclusiveContent {
                forRepository { maven { url = uri(androidxRepo) } }
                filter { includeGroup("androidx.compose.remote") }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "siegeweave"

include(":sim", ":content", ":ai", ":net", ":render", ":ui-rc", ":app", ":headless")
