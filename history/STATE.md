# Project State (JimmNext — OSCAR / ICQ Multiplatform Client)

- **Last Updated:** 2026-12-27 00:55 (+08:00)
- **Active History Log:** `history/2026-12-27.md` (предыдущий: `history/2026-12-26.md`)
- **GitHub Repository:** `https://github.com/madreado/JimmNext` (public, branch `main`)
- **Test UIN (icq.jimm.online):** `900900` *(пароль никогда не хранится в репозитории или истории)*
- **Current Stage:** Этап 2–3 — **Собраны оба клиента из единой KMP/CMP кодовой базы: Android APK (`apps/androidApp/build/outputs/apk/debug/androidApp-debug.apk`, 28.9 МБ) и портативный Windows `JimmNext.exe` (`apps/desktopApp/build/compose/binaries/main/app/JimmNext/JimmNext.exe`). 18/18 тестов PASSED, `verifyCommonMainPurity` OK.**

## Что уже сделано
- **Этап 0–1:** KMP монорепозиторий, `AGENTS.md`, `docs/ADR-001..005`, `docs/PRODUCT_VISION.md`, pure-KMP ядро `core:oscar-core`, `OscarProtocolAdapter` (+ `setStatus`), `tools/oscar-cli`. **18/18 тестов PASSED**, `verifyCommonMainPurity` OK.
- **Этап 2 (Desktop Windows v1.0-preview на `icq.jimm.online:5193` TLS):**
  - Единая бесшовная кастомная шапка окна (`undecorated = true` + исправленный `WindowDraggableArea` без перехвата кликов + `─/□/✕` в цветах темы).
  - Новая фирменная иконка-цветок в стиле ICQ (7 изумрудных + 1 красный лепесток + золотой центр) для Desktop (`.ico` + PNG в окне и шапке) и Android (`mipmap-xxxhdpi`).
  - Живые GPU-анимации, **36 анимированных Колобков** (Google Noto Animated WebP Apache 2.0 + загрузчик своей `.gif`-папки) с мгновенной отправкой по клику и слайдером `22..52dp`, **24 студийных WAV-звука** (12 нарезок Lyria + CC0 + свой `.wav`).
  - 6 живых основных OSCAR-статусов + 32 X-статуса, ПКМ/long-press меню на контактах и сообщениях, папки, бан-лист, поиск в чате, дата диалога, автосохранение настроек (`DesktopPrefsStorage.kt`), портативный `JimmNext.exe`.
- **Этап 3 (Android Mobile Client — `:apps:androidApp`, `dev.jimmnext.android`):**
  - Подключён Android SDK (`compileSdk 35`, `minSdk 26`, `targetSdk 35`) и `androidTarget()` во всех модулях `core:*` и `ui:*`.
  - Реализованы `MainActivity` + `JimmNextApplication` (сохранение сессии при повороте экрана), `OscarForegroundService` (`remoteMessaging`), `AndroidSoundEngine` (`MediaPlayer` + выбор `.wav`), `AndroidAnimatedKolobok` (`ImageDecoder`/`AnimatedImageDrawable`), `AndroidPrefsStorage` (`SharedPreferences`, без паролей).
  - Собран рабочий `apps/androidApp/build/outputs/apk/debug/androidApp-debug.apk` (28.9 МБ, все 36 WebP + 24 WAV + иконки внутри).

## Следующие 3 шага (короткими итерациями)
1. **Проверка на реальном Android-смартфоне:** доработка мобильной эргономики по обратной связи пользователя (адаптация шрифтов, отступов, клавиатуры, уведомлений о новых сообщениях в шторке Android, свайп-назад).
2. **Локальная база переписки + защищённое хранение пароля (`:core:data`):** SQLite + `FTS5` + `Outbox` (`ADR-003`/`ADR-005`) + Android Keystore / Windows DPAPI — чтобы история чатов сохранялась между перезапусками и не приходилось каждый раз вводить пароль.
3. **Серверные фичи `icq.jimm.online` + второй протокол:** декодирование живых X-статусов собеседников из Capabilities, синхронизация анкеты `Meta 0x0015` + аватаров `BART 0x0010`, каталог «С кем пообщаться» и/или первый второй протокол (**XMPP** по `ADR-005`).
