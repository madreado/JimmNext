# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-26 14:10 (+08:00)
- **Active History Log:** `history/2026-12-26.md` (предыдущий: `history/2026-12-25.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2 — **Собран и упакован самостоятельный портативный `JimmNext.exe` (`apps/desktopApp/build/compose/binaries/main/app/JimmNext/JimmNext.exe`, 18/18 тестов PASSED, `verifyCommonMainPurity` OK).**

## Что уже сделано
- **Этап 0–1:** KMP монорепозиторий, `AGENTS.md`, `docs/ADR-001..005`, `docs/PRODUCT_VISION.md`, pure-KMP ядро `core:oscar-core`, `OscarProtocolAdapter` (+ `setStatus`), `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (Упакованный Desktop v1.0-preview на `icq.jimm.online:5193` TLS):**
  - Единая бесшовная кастомная шапка окна (`undecorated = true` + `WindowDraggableArea` + `─/□/✕` в цветах темы).
  - Живые GPU-анимации (`Animatable` вылет пузырей, выезд карточки контакта, масштабирование модалок, раскрытие пикера/поиска, морфинг кнопки отправки).
  - **36 анимированных Колобков** (Google Noto Animated WebP Apache 2.0 + загрузчик своей `.gif`-папки QIP/Jimm) с мгновенной отправкой по клику (настраиваемо) и слайдером размера `22..52dp`.
  - **23 студийных WAV-звука** (12 нарезок Lyria + 11 CC0 + кнопка «📂 Свой `.wav`»).
  - Крупные статусы (6 живых основных OSCAR-статусов с отправкой на сервер + 32 X-статуса), ПКМ на контактах и сообщениях, папки, бан-лист, поиск в чате, дата диалога, автосохранение настроек/профиля/аватара/папок/бан-листа (`DesktopPrefsStorage.kt`).
  - Портативный дистрибутив `JimmNext.exe` (`:apps:desktopApp:createDistributable`).

## Следующие 3 шага (короткими итерациями)
1. **Локальная база переписки + защищённое хранение пароля (`:core:data`):** SQLite + `FTS5` + `Outbox` (`ADR-003`/`ADR-005`) + Windows DPAPI / Android Keystore — чтобы история чатов сохранялась между перезапусками и не приходилось каждый раз вводить пароль.
2. **Серверные фичи `icq.jimm.online`:** декодирование живых X-статусов собеседников из Capabilities, загрузка/выгрузка анкеты `Meta 0x0015` + аватаров `BART 0x0010` и каталог «С кем пообщаться» + нарезка дополнительных свежих звуков.
3. **Android APK (`:apps:androidApp` + `OscarForegroundService`)** и/или первый второй протокол (**XMPP** по `ADR-005`).
