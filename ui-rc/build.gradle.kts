import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "io.github.hoford.siegeweave.uirc"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()

    defaultConfig {
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// ---- RemoteCompose documents ---------------------------------------------------------------------------
// `tools/build-docs.mjs` writes each document as JSON (labels come from the content files, pictures from
// `assets/rc/parts.json`), then validates
// and compiles it to `.rc` with the owner's `rc.mjs`. The `.rc` files ship as assets under `rc/`.
// The tool's path is `rc.tool` in local.properties, or the RC_TOOL environment variable.
val rcTool: String? =
    rootProject.file("local.properties").takeIf { it.isFile }?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }.getProperty("rc.tool")
    } ?: System.getenv("RC_TOOL")
val contentDir = rootProject.layout.projectDirectory.dir("content")

abstract class CompileRcDocuments : Exec() {
    /** The JSON sources as written, kept for reading. */
    @get:OutputDirectory
    abstract val jsonDir: DirectoryProperty

    /** Asset root; the documents go in its `rc` folder. */
    @get:OutputDirectory
    abstract val assetsDir: DirectoryProperty
}

val compileRcDocuments =
    tasks.register<CompileRcDocuments>("compileRcDocuments") {
        group = "build"
        description = "Generates, validates and compiles the RemoteCompose documents."
        val script = layout.projectDirectory.file("tools/build-docs.mjs").asFile
        val content = contentDir.asFile
        val tool = rcTool
        inputs.file(script)
        val parts =
            rootProject.layout.projectDirectory
                .file("assets/rc/parts.json")
                .asFile
        inputs.files(fileTree(contentDir) { include("*.json", "missions/*.json") })
        inputs.file(parts)
        inputs.file(rootProject.file("docs/CAMPAIGN-GUIDE.md"))
        inputs.dir(rootProject.file("docs/campaign"))
        inputs.property("rcTool", tool ?: "")
        if (tool != null) inputs.file(tool).withPathSensitivity(PathSensitivity.NONE)
        jsonDir.set(layout.buildDirectory.dir("rc-json"))
        doFirst {
            requireNotNull(tool) {
                "Set rc.tool in local.properties (or RC_TOOL) to the path of rc.mjs, the RemoteCompose JSON compiler."
            }
            commandLine(
                "node",
                script.path,
                content.path,
                parts.path,
                jsonDir.get().asFile.path,
                assetsDir.get().asFile.path,
                tool,
            )
        }
    }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(compileRcDocuments, CompileRcDocuments::assetsDir)
    }
}

dependencies {
    api(project(":sim"))
    // For CharacterStage, the hand-off between the libGDX thread and the character views.
    api(project(":render"))
    implementation(libs.remote.core)
    implementation(libs.remote.player.core)
    implementation(libs.remote.player.view)

    testImplementation(project(":content"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(kotlin("test-junit5"))
    testRuntimeOnly(libs.junit.launcher)
}
