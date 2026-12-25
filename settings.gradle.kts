pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "JimmNext"

// Этап 0–1: кроссплатформенное ядро протокола, транспорт и консольный инструмент отладки
include(
    ":core:oscar-core",
    ":core:platform",
    ":core:domain",
    ":tools:oscar-cli",
)

// Этап 2+: будут подключены после настройки Android SDK / Room / CMP
// include(":core:data", ":ui:designsystem", ":ui:shared-ui", ":apps:androidApp", ":apps:desktopApp")
