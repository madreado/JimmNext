# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 15:21 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2 — **Живой Compose Multiplatform Desktop клиент работает на `icq.jimm.online:5193` (TLS) с полным базовым мессенджер-UX (плотность, смайлы, 32 X-статуса, ПКМ/копирование/выделение, мультиаккаунтность).**

## Что уже сделано
- **Этап 0–1:** KMP монорепозиторий, `AGENTS.md`, `docs/ADR-001..005`, `docs/PRODUCT_VISION.md`, полное pure-KMP ядро `core:oscar-core`, `OscarProtocolAdapter`, `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (UI + Desktop MVP — ПРОВЕРЕНО ВЖИВУЮ на `icq.jimm.online:5193`):**
  - `:ui:designsystem` — *Neo-Jimm Pro Dark/Light* + *Emerald Air* + *Obsidian Silk*, `JimmDensityMode` (**Ультра / Компакт / Свободно**), `ElasticFolderTabs`.
  - `:ui:shared-ui` — `LoginScreen` (с `Enter` на пароле), компактный 2-строчный ростер + inline-пузыри, **`SelectionContainer` + контекстное меню по ПКМ / долгому нажатию** (копирование, мульти-выделение, цитирование, теги Суверенной памяти, удаление), панель **`☺` смайлов / 24 классики ICQ + 32 эмодзи**, **32 X-статуса с произвольным текстом**, **мультиаккаунтность в «Настройки → Аккаунты»**, карточка контакта (свайп вправо + клик вне), `🧪 Lab`.
  - `:apps:desktopApp` + `run-desktop.bat` — проверено вживую с `GameBot` и `DeepSeek` (кириллица, Capabilities, `SERVER_ACK`, корректные стрелки `→/←` в Lab).

## Следующие 3 шага (Этап 2 — короткими атомарными шагами)
1. Добавить локальное хранилище (`:core:data` — SQLite + `FTS5` + `Outbox` по схеме `ADR-003` + `ADR-005`) и защищённое хранение паролей (`SecretStore`: Windows DPAPI / Android Keystore), чтобы сохранялись история, теги и добавленные аккаунты между перезапусками.
2. Прокинуть отправку выбранного X-статуса и реального `PresenceStatus` (Онлайн / Отошёл / Занят / Невидимка) в живой протокол OSCAR + загрузку BART-аватаров.
3. Подключить Android SDK + `:apps:androidApp` (`OscarForegroundService(remoteMessaging)` + сборка Android APK).
