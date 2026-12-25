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
    ":ui:designsystem",
    ":ui:shared-ui",
    ":apps:desktopApp",
    ":tools:oscar-cli",
)

// Следующие модули Этапа 2+:
// include(":core:data", ":apps:androidApp")
