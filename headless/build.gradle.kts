plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

dependencies {
    implementation(project(":sim"))
    implementation(project(":content"))
    implementation(project(":ai"))
}

application {
    mainClass = "io.github.hoford.siegeweave.headless.MainKt"
}
