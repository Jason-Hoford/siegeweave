import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.spotless)
}

// ---- Format and style lint (ktlint through Spotless) -----------------------
// `./gradlew spotlessApply` formats; `spotlessCheck` runs as part of `check`.
spotless {
    kotlin {
        target("*/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("*.gradle.kts", "*/*.gradle.kts")
        ktlint(libs.versions.ktlint.get())
    }
}

// ---- Shared setup for the pure Kotlin/JVM modules --------------------------
subprojects {
    plugins.withId("org.jetbrains.kotlin.jvm") {
        extensions.configure<KotlinJvmProjectExtension> {
            compilerOptions {
                jvmTarget = JvmTarget.JVM_17
                allWarningsAsErrors = true
            }
        }
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        dependencies {
            "testImplementation"(platform(libs.junit.bom))
            "testImplementation"(libs.junit.jupiter)
            "testImplementation"(kotlin("test"))
            "testRuntimeOnly"(libs.junit.launcher)
        }
    }
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging {
            events("failed", "skipped")
            exceptionFormat = TestExceptionFormat.FULL
        }
    }
}

// ---- Module rules from CLAUDE.md -------------------------------------------
// `sim` must stay pure: no dependencies on other modules and no Android imports.
val checkModuleRules =
    tasks.register("checkModuleRules") {
        group = "verification"
        description = "Checks that sim has no module dependencies, no Android imports and nothing non-deterministic."
        val simBuildFile = file("sim/build.gradle.kts")
        val simSources = fileTree("sim/src") { include("**/*.kt", "**/*.java") }
        inputs.file(simBuildFile)
        inputs.files(simSources)
        doLast {
            val problems = mutableListOf<String>()
            // Tests may use the shipped content; the module itself may use nothing.
            val shipped = simBuildFile.readLines().filterNot { it.trim().startsWith("testImplementation") }
            if (shipped.any { Regex("""project\s*\(""").containsMatchIn(it) }) {
                problems += "sim/build.gradle.kts depends on another module"
            }
            // Determinism: game logic is integer-only, with no hash-ordered collections, clocks or outside randomness.
            val banned =
                listOf(
                    Regex("""\b(Float|Double|toFloat|toDouble)\b""") to "floating point",
                    Regex("""\b(HashMap|HashSet|hashMapOf|hashSetOf)\b""") to "hash-ordered collection",
                    Regex("""\b(currentTimeMillis|nanoTime|Instant|Clock)\b""") to "wall-clock read",
                    Regex(
                        """\b(kotlin\.random|java\.util\.Random|Math\.random|ThreadLocalRandom)\b""",
                    ) to "outside RNG",
                    Regex("""(?<!Strict)\bMath\.|\bkotlin\.math\b""") to "platform math (use integers or StrictMath)",
                )
            simSources.files.sorted().forEach { f ->
                val gameLogic = f.invariantSeparatorsPath.contains("/src/main/")
                f.readLines().forEachIndexed { i, line ->
                    val where = "${f.relativeTo(rootDir)}:${i + 1}"
                    if (Regex("""^\s*import\s+(android|androidx)\.""").containsMatchIn(line)) {
                        problems += "$where: Android import in sim"
                    }
                    val code = line.substringBefore("//").trim()
                    if (gameLogic && !code.startsWith("*") && !code.startsWith("/*")) {
                        banned.forEach { (pattern, what) ->
                            if (pattern.containsMatchIn(code)) problems += "$where: $what in sim"
                        }
                    }
                }
            }
            if (problems.isNotEmpty()) throw GradleException(problems.joinToString("\n"))
        }
    }

tasks.named("check") {
    dependsOn(checkModuleRules)
}

tasks.register("format") {
    group = "formatting"
    description = "Formats all Kotlin sources."
    dependsOn("spotlessApply")
}
