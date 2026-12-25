# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-25 16:33 (+08:00)
- **Active History Log:** `history/2026-12-25.md` (предыдущий: `history/2026-12-24.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2 — **Полнофункциональный Desktop MVP (Neo-Jimm Pro) на `icq.jimm.online:5193` (TLS) готов и собран (`BUILD SUCCESSFUL` 6s, `verifyCommonMainPurity` OK, 18/18 тестов).**

## Что уже сделано
- **Этап 0–1:** KMP монорепозиторий, `AGENTS.md`, `docs/ADR-001..005`, `docs/PRODUCT_VISION.md`, pure-KMP ядро `core:oscar-core`, `OscarProtocolAdapter`, `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (UI + Desktop MVP — ПРОВЕРЕНО ВЖИВУЮ):**
  - `:ui:designsystem` — *Neo-Jimm Pro / Emerald Air / Obsidian Silk*, `JimmDensityMode`, `ProtocolBadgeStyle` (6dp-точка / текст / скрыть), **18 анимированных векторных Колобков (`KolobokArt.kt`)** с настраиваемым размером `22..52dp`.
  - `:ui:shared-ui` — `LoginScreen` (`Enter`), ПКМ на сообщениях (копирование, выделение, цитата, теги, удаление) и на контактах (**Закрепить, Мьют, Переместить в папку, Бан, Удалить**), кнопка `+` папок, **`🔍` поиск внутри чата**, **плашка даты диалога**, `ContactDrawer`, **2-панельный центр `⚙ Настройки` (7 разделов: Профиль с фото-аватаром, Аккаунты/протоколы, Дизайн + размер Колобков, Звук «О-оу!», Бан-лист + Антиспам, Папки, Lab)**, 32 X-статуса.
  - `:apps:desktopApp` — `DesktopMain.kt` (нативный диалог выбора фото-аватара, реальная дата/время) + **`DesktopSoundEngine.kt`** (синтез классического «О-оу!», тик отправки, онлайн-звук).

## Следующие 3 шага (короткими итерациями)
1. **Локальная БД + сохранение паролей (`:core:data`):** SQLite + `FTS5` + `Outbox` по `ADR-003`/`ADR-005` + `SecretStore` (чтобы история, аватарка, анкета, папки, бан-лист и аккаунты сохранялись между запусками).
2. **Серверные фичи `icq.jimm.online` (по скриншотам `jimm/`):** декодирование живых X-статусов собеседников из Capabilities, реальная смена статуса/приватности на сервере, загрузка/выгрузка анкеты `Meta 0x0015` + аватаров `BART 0x0010` и каталог «С кем пообщаться».
3. **Android APK (`:apps:androidApp`)** и/или первый второй протокол (**XMPP** по `ADR-005`).
