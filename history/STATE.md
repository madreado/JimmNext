# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 14:12 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 1 (`core:oscar-core`) и рефакторинг `core:domain` под `ADR-005` ЗАВЕРШЕНЫ (`BUILD SUCCESSFUL`, 14/14 тестов, `verifyCommonMainPurity` OK). Идёт Design-in-the-Loop согласование дизайна Этапа 2 через живой прототип **JimmNext Design & Motion Studio**.

## Что уже сделано
- **Этап 0:** `AGENTS.md`, `docs/ARCHITECTURE_REVIEW.md`, `docs/PROJECT_PLAN.md`, `docs/PRODUCT_VISION.md`, `docs/adr/ADR-001..005.md`, `docs/JIMM_ONLINE_CAPABILITIES.md`, `docker/docker-compose.yml`, GitHub `madreado/JimmNext`, JDK 21 + MinGit + Gradle Wrapper 8.14.3.
- **Этап 1 (`core:oscar-core` + `core:domain` по `ADR-005`):**
  - Полное pure-KMP ядро OSCAR (`FlapFrame`, `Tlv`, `SnacPacket` с `0x8000`+`0x0001`, `Cp1251Codec`/`Utf16BeCodec`, `OscarCrypto`, `BucpProtocol`, `FlapRoastedAuth`, `OServiceProtocol`, `OscarRateLimiter`, `SsiProtocol`, `BuddyProtocol`, `IcbmProtocol`, `OscarSession`, `RedactedPacketTap`) + `tools/oscar-cli`.
  - Протокольно-нейтральный `core:domain/DomainModels.kt` (`ProtocolId`, `PersonId`, `PeerId`, `ClientMessageId`, `ProtocolCapabilities`, `ProtocolAdapter`, `FailoverPolicy`, `MessageTag`, `DomainMessageEnvelope`).
  - Тесты: **14/14 PASSED**, `verifyCommonMainPurity` OK, живой зонд `900900` на `icq.jimm.online:5193` (TLS) — OK.
- **Этап 2 (начало — Design-in-the-Loop):**
  - Собран живой кликабельный прототип-студия `jimmnext_design_studio.html` (3 концепции, Light/Dark, Mobile Parallax / Desktop 2-pane, Slow-Mo 2.5×, Send Morph, Elastic Tab Pill, Failover, JOP-капсула, Суверенная память, Колобки, X-статусы + «Умный Швейцар»).
  - *(Не закоммичены на GitHub: `DomainModels.kt`, `ADR-004`, `ADR-005`, `PRODUCT_VISION.md`, `history/` — запушим после фиксации дизайн-выбора.)*

## Следующие 3 шага (Этап 2 — короткими атомарными шагами)
1. Согласовать с пользователем выбранную визуальную концепцию и правки по итогам живого кликанья прототипа, обновить `ADR-004` и запушить текущий коммит на GitHub.
2. Подключить Compose Multiplatform (`ui:designsystem` + `ui:shared-ui` + `apps:desktopApp`) с утверждёнными токенами и GPU-анимациями, подключить живую `OscarSession` (через `OscarProtocolAdapter`) для входа на `icq.jimm.online:5193` (`900900`).
3. Подключить Room KMP (`core:data` по схеме `ADR-003` + `ADR-005` с `persons`, `person_routes`, `messages_fts`, `outbox`) и `apps:androidApp` (`OscarForegroundService`).
