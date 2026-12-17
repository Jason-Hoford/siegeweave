plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":sim"))
    testImplementation(project(":content"))
    testImplementation(project(":ai"))
}
