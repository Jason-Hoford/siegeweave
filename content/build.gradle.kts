plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":sim"))
}

// The data files live at the top of this module (units.json, structures.json, missions/) so people can
// edit them without digging through source folders. They ship under `content/` on the classpath.
tasks.processResources {
    from(projectDir) {
        include("*.json", "missions/*.json")
        into("content")
    }
}
