# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 12:40 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Current Stage:** Этап 0 полностью завершён; в Этапе 1 готов, скомпилирован и протестирован (10/10) базовый слой FLAP/SNAC/TLV/CP1251/BUCP/Transport.

## Что уже сделано
- Созданы `AGENTS.md`, `README.md`, `docs/ARCHITECTURE_REVIEW.md`, `docs/PROJECT_PLAN.md`, `docs/adr/ADR-001..004.md`, `docs/JIMM_ONLINE_CAPABILITIES.md`, `docker/docker-compose.yml`.
- Настроена локальная среда: Eclipse Temurin JDK 21, MinGit 2.56.1, GitHub CLI (`gh 2.108.0`, авторизован `madreado`), Gradle Wrapper `8.14.3`.
- Собран KMP-каркас (`:core:oscar-core`, `:core:platform`, `:core:domain`, `:tools:oscar-cli`) с автоматической проверкой чистоты `verifyCommonMainPurity` (0 запрещённых импортов в `commonMain`).
- Написан и проверен фундамент `oscar-core`: `BinaryCodec`, `FlapFrame`, `Tlv`, `SnacPacket` (`0x8000` vs `0x0001`), `Cp1251Codec`/`OscarTextCodec`, `OscarCrypto` (BUCP Strong/Weak MD5 + Roasted), `OscarTransport`, `FlapWriter`, `RedactedPacketTap`, `BucpProtocol`, `JvmOscarTransport`, `OscarCliMain`.
- Проверена сборка и тесты: `verifyCommonMainPurity` PASSED, `OscarProtocolTest` 10/10 PASSED, живой `oscar-cli probe` на `icq.jimm.online:5193` (TLS) — OK.
- Проект опубликован на GitHub (`madreado/JimmNext`).

## В работе / Открытые пункты
- Для снятия полной матрицы BOS-семейств `icq.jimm.online` (`SNAC 0x0001/0x0003`) нужен тестовый UIN на `icq.jimm.online` (либо запуск локального Docker Open OSCAR Server).
- Для Этапа 2 (Android APK) позже потребуется Android SDK (или Android Studio).

## Следующие 3 шага (Этап 1 — завершение ядра `oscar-core`)
1. Реализовать **Rate Limiter** (`SNAC 0x0001/0x0007` и `0x0001/0x000A`) и полный **OService (`0x0001`)** handshake (`Host Online`, `Client Versions`, `Rate Params`, `Client Ready`, `Service Error`).
2. Реализовать **SSI (`0x0013`)** (загрузка ростера с поддержкой фрагментации `0x0001`, группы/контакты/приватность, `SSI_ACTIVATE`) и **Buddy (`0x0003`)** (статусы онлайн/оффлайн).
3. Реализовать **ICBM (`0x0004`)** (отправка/приём сообщений UTF-16BE + CP1251, ACK доставки, оффлайн-сообщения), `OscarSession` FSM + `FakeOscarServer` для сквозного интеграционного теста в `commonTest`.
