# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-26 12:26 (+08:00)
- **Active History Log:** `history/2026-12-26.md` (предыдущий: `history/2026-12-25.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2 — **Desktop MVP (Neo-Jimm Pro) работает вживую на `icq.jimm.online:5193` (TLS) с нативным Skia-плеером анимированных WebP/GIF и библиотекой 23 студийных WAV-звуков (12 нарезок Lyria + 11 CC0).**

## Что уже сделано
- **Этап 0–1:** KMP монорепозиторий, `AGENTS.md`, `docs/ADR-001..005`, `docs/PRODUCT_VISION.md`, pure-KMP ядро `core:oscar-core`, `OscarProtocolAdapter`, `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (UI + Desktop MVP + Медиа/Звуки):**
  - `:ui:designsystem` — *Neo-Jimm Pro / Emerald Air / Obsidian Silk*, `JimmDensityMode`, `ProtocolBadgeStyle` (6dp-точка), `LocalKolobokRenderer` для нативной анимации WebP/GIF.
  - `:ui:shared-ui` — `LoginScreen` (`Enter`), ПКМ на сообщениях и контактах (Закрепить, Мьют, Папки, Бан, Удалить), `+` папок, `🔍` поиск по чату, дата диалога, `ContactDrawer`, 2-панельный центр `⚙ Настройки` (7 разделов: Профиль с фото-аватаром, Аккаунты/протоколы, Дизайн + свой GIF-пак + размер, Звуки из 23 WAV + свой WAV, Бан-лист + Антиспам, Папки, Lab), 32 X-статуса.
  - `:apps:desktopApp` — `AnimatedMediaEngine.kt` (Skia `Codec`: 18 Google Noto Animated Emoji WebP Apache 2.0 + загрузка пользовательской папки `.gif`-Колобков QIP/Jimm), `DesktopSoundEngine.kt` (23 реальных WAV: 12 нарезок из Lyria-треков пользователя + 11 CC0 Kenney/akx + выбор локального `.wav`).

## Следующие 3 шага (короткими итерациями)
1. **Локальная БД + сохранение паролей и настроек (`:core:data`):** SQLite + `FTS5` + `Outbox` по `ADR-003`/`ADR-005` + `SecretStore` (Windows DPAPI / Android Keystore) — чтобы история, выбранные звуки, GIF-пак, аватарка, анкета, папки, бан-лист и аккаунты сохранялись при перезапуске.
2. **Серверные фичи `icq.jimm.online` (по скриншотам `jimm/`):** декодирование живых X-статусов собеседников из Capabilities, реальная смена статуса/приватности на сервере, анкета `Meta 0x0015` + аватары `BART 0x0010` и каталог «С кем пообщаться».
3. **Android APK (`:apps:androidApp`)** и/или первый второй протокол (**XMPP** по `ADR-005`).
