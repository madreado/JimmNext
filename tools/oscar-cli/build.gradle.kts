plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("dev.jimmnext.cli.OscarCliMainKt")
}

dependencies {
    implementation(project(":core:oscar-core"))
    implementation(project(":core:platform"))
    implementation(libs.kotlinx.coroutines.core)
}
