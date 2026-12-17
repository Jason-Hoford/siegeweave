plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    // Tests only: the rules are tried with the numbers the game ships.
    testImplementation(project(":content"))
}
