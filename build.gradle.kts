plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}

// Автоматическая проверка инварианта AGENTS.md §4.1:
// в commonMain запрещены импорты java.*, javax.*, android.*, androidx.appcompat.*
val forbiddenCommonImports = listOf(
    Regex("""^\s*import\s+java\."""),
    Regex("""^\s*import\s+javax\."""),
    Regex("""^\s*import\s+android\."""),
    Regex("""^\s*import\s+androidx\.appcompat\."""),
)

tasks.register("verifyCommonMainPurity") {
    group = "verification"
    description = "Fails build if any Kotlin source in commonMain imports java.*, javax.*, or android.*"

    doLast {
        val violations = mutableListOf<String>()
        rootDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val normalized = file.invariantSeparatorsPath
                normalized.contains("/src/commonMain/") && !normalized.contains("/build/")
            }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    if (forbiddenCommonImports.any { it.containsMatchIn(line) }) {
                        violations += "${file.relativeTo(rootDir)}:${idx + 1}: $line"
                    }
                }
            }

        if (violations.isNotEmpty()) {
            error(
                "Forbidden platform imports detected in commonMain (AGENTS.md §4.1):\n" +
                    violations.joinToString("\n")
            )
        }
        logger.lifecycle("verifyCommonMainPurity: OK (0 forbidden imports in commonMain)")
    }
}

subprojects {
    tasks.matching { it.name == "check" }.configureEach {
        dependsOn(rootProject.tasks.named("verifyCommonMainPurity"))
    }
}
