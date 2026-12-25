# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 12:58 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 1 (`core:oscar-core`) ЗАВЕРШЁН (14/14 тестов, `verifyCommonMainPurity` OK). Переходим к Этапу 2 (`ui:designsystem` + `ui:shared-ui` + `core:data` + Desktop/Android MVP).

## Что уже сделано
- **Этап 0:** `AGENTS.md` (19.6 КБ), `docs/ARCHITECTURE_REVIEW.md`, `docs/PROJECT_PLAN.md`, `docs/adr/ADR-001..004.md` (включая Performance & Motion Budget в `ADR-004`), `docs/JIMM_ONLINE_CAPABILITIES.md`, `docker/docker-compose.yml`, GitHub `madreado/JimmNext`, JDK 21 + MinGit + Gradle Wrapper 8.14.3.
- **Этап 1 (`core:oscar-core`, 100% pure KMP `commonMain`):**
  - Бинарный слой: `BinaryCodec`, `FlapFrame`, `Tlv`, `SnacPacket` (`0x8000` LTLV + `0x0001` фрагментация), `Cp1251Codec`/`Utf16BeCodec`/`OscarTextCodec`.
  - Криптография и авторизация: `OscarCrypto` (BUCP Strong/Weak MD5 + FLAP Roasted), `BucpProtocol`, `FlapRoastedAuth`.
  - Транспорт и безопасность: `OscarTransport`, `JvmOscarTransport` (TLS+TCP), `FlapWriter`, `RedactedPacketTap` (маскирует пароли и cookies).
  - Протокольные обработчики и FSM: `OServiceProtocol` (`0x0001`), `OscarRateLimiter`, `SsiProtocol` + `SsiRosterAssembler` (`0x0013`), `BuddyProtocol` (`0x0003`), `IcbmProtocol` (`0x0004`), `OscarSession`.
  - Консольный клиент `tools/oscar-cli` (`probe`, `discover`, `chat`).
  - Тесты: **14/14 PASSED** (`OscarProtocolTest` + `OscarSessionAndHandlersTest` с `FakeOscarServer`), живой зонд `900900` на `icq.jimm.online:5193` (TLS) — OK.

## Следующие 3 шага (Этап 2 — Молниеносный стильный UI + хранение данных)
1. Подключить Compose Multiplatform (`ui:designsystem` + `ui:shared-ui` + `apps:desktopApp`) по `ADR-004` (единая палитра *Telegram × ICQ New*, Light/Dark, Performance & Motion Budget, адаптивная раскладка 1-pane Mobile / 2-pane Desktop).
2. Реализовать основные экраны (Вход с `icq.jimm.online:5193 TLS` и UIN `900900`, Список чатов с папками-группами SSI, Экран чата с пузырями, галочками доставки, статусами и быстрыми GPU-анимациями) и подключить их напрямую к `OscarSession` (с локальным кэшем/Outbox).
3. Подключить Android SDK / `apps:androidApp` + `OscarForegroundService(remoteMessaging)` и Room KMP для сборки Android APK.
