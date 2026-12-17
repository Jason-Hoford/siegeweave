plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":sim"))
    api(libs.gdx)
    testImplementation(project(":content"))
}
