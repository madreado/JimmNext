import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":ui:shared-ui"))
    implementation(project(":ui:designsystem"))
    implementation(project(":core:domain"))
    implementation(project(":core:oscar-core"))
    implementation(project(":core:platform"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
}

compose.desktop {
    application {
        mainClass = "dev.jimmnext.desktop.DesktopMainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "JimmNext"
            packageVersion = "1.0.0"
            windows {
                iconFile.set(project.file("icons/jimmnext.ico"))
            }
        }
    }
}
