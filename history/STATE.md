# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 14:58 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2 — **ПЕРВЫЙ ЖИВОЙ ВХОД И ПЕРЕПИСКА НА `icq.jimm.online:5193` (TLS) ЧЕРЕЗ JIMMNEXT DESKTOP УСПЕШНЫ!** Краш на нулевом cookie ботов (`0000000000000000`) исправлен.

## Что уже сделано
- **Этап 0–1:** KMP монорепозиторий, `AGENTS.md`, `docs/ADR-001..005`, `docs/PRODUCT_VISION.md`, полное pure-KMP ядро `core:oscar-core`, `OscarProtocolAdapter`, `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (UI + Desktop MVP — ПРОВЕРЕНО ВЖИВУЮ):**
  - `:ui:designsystem` — пресет *Neo-Jimm Pro Dark/Light*, `24.dp` пузыри, GPU `ElasticFolderTabs`.
  - `:ui:shared-ui` — экран входа (`icq.jimm.online:5193 TLS`), адаптивный 1-pane/2-pane чат, карточка контакта (клик вне + свайп вправо), `⚙ Настройки + 🧪 Lab` (`RedactedPacketTap`), X-статусы, русские статусы, время `HH:mm`, защита от дублей `0000000000000000`.
  - `:apps:desktopApp` + `run-desktop.bat` — живой вход под `900900`, ростер SSI (`PublicChat`, `OpenAI`, `GameBot`, `DeepSeek`, `Walls`), Capabilities (`QIP Infium`, `Jimm`, `ICQ / UTF-8`), кириллица и `SERVER_ACK` подтверждены на реальном сервере!

## Следующие 3 шага (Этап 2 — короткими атомарными шагами)
1. Проверить живую переписку в обновлённом `run-desktop.bat` (боты `GameBot` / `DeepSeek` / `OpenAI` + карточка контакта + `🧪 Lab`).
2. Добавить локальную БД и Outbox (`:core:data`: SQLite / Room KMP по схеме `ADR-003` + `ADR-005` — сохранение истории, тегов Суверенной памяти, FTS5-поиск и запоминание аккаунта в защищённом хранилище, чтобы не вводить пароль заново).
3. Подключить Android SDK + `:apps:androidApp` (`OscarForegroundService(remoteMessaging)` + сборка Android APK).
