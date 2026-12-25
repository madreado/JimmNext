# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 14:40 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2 в активной сборке — **Compose Multiplatform UI + Desktop MVP ГОТОВЫ и компилируются (`BUILD SUCCESSFUL`, 18/18 тестов, `verifyCommonMainPurity` OK)**.

## Что уже сделано
- **Этап 0:** `AGENTS.md`, `docs/ARCHITECTURE_REVIEW.md`, `docs/PROJECT_PLAN.md`, `docs/PRODUCT_VISION.md`, `docs/adr/ADR-001..005.md` (включая утверждённый пресет *Neo-Jimm Pro Dark · 24dp · Компакт*), `docs/JIMM_ONLINE_CAPABILITIES.md`, `docker/docker-compose.yml`, GitHub `madreado/JimmNext`.
- **Этап 1 (`core:oscar-core` + `core:domain`):** полное pure-KMP ядро OSCAR + `OscarProtocolAdapter` (`ADR-005`) + `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (UI + Desktop MVP):**
  - `:ui:designsystem` — единая дизайн-система *Neo-Jimm Pro* (`Dark`/`Light`, `Emerald Air`, `Obsidian Silk`, `24.dp` пузыри, GPU `ElasticFolderTabs`).
  - `:ui:shared-ui` — `MessengerStore` (UDF), `LoginScreen` (`icq.jimm.online:5193 TLS`, `900900` + Демо-режим), адаптивный `MessengerShell` (Mobile 1-pane / Desktop 2-pane), `ContactInfoDrawer` (по клику на аватарку/имя), `SettingsAndLabModal` (с `RedactedPacketTap`), `PresenceQuickModal`.
  - `:apps:desktopApp` — запускаемое Compose Desktop приложение (`.\gradlew.bat :apps:desktopApp:run`), подключённое к живому `OscarSession` + `JvmOscarTransport`.

## Следующие 3 шага (Этап 2 — короткими атомарными шагами)
1. Запустить и проверить живое окно `:apps:desktopApp:run` (вход `900900` на `icq.jimm.online:5193` TLS + Демо-режим) и при необходимости отполировать детали анимаций (Send Morph, Колобки).
2. Добавить локальное хранение и Outbox (`:core:data`: SQLite / Room KMP по схеме `ADR-003` + `ADR-005` с `persons`, `person_routes`, `messages_fts`, `outbox`, `SecretStore` DPAPI/Keystore).
3. Подключить Android SDK + `:apps:androidApp` (`OscarForegroundService(remoteMessaging)` + сборка Android APK).
