# Архитектурный аудит предварительного проектирования (JimmNext / OSCAR)

**Дата аудита:** 2026-12-24  
**Роль:** System Architect  
**Объект анализа:** `Легендарный мессенджер Jimm.docx` / `Легендарный мессенджер Jimm.pdf`  
**Целевой контекст:** Клиент OSCAR для подключения к `jimm.online` (и другим OSCAR-серверам). Старт на Android с обязательной перспективой портирования на Desktop (Windows, macOS) и iOS.

---

## 1. Итоговый вердикт

Предварительное проектирование **хорошо продумано на продуктовом и концептуальном уровне** (дизайн *Telegram × ICQ New*, разделение ядра и UI, учёт кодировок и Doze-режима Android), **но не готово к прямому старту разработки без архитектурной переработки**.

Если начать реализацию буквально по исходному черновику, проект столкнётся с тремя системными проблемами:
1. **Закрыт путь на iOS** из-за привязки `oscar-core` к `java.io`/`java.nio` и Android-only Room/Compose.
2. **Конкретные баги и пробелы в протоколе OSCAR** (перепутан бит флага SNAC `0x0001` vs `0x8000`, нет Rate Limiter, неверный дефолтный хост/порт `jimm.online`, нет поддержки вторичных соединений, небезопасный многопоточный FLAP writer).
3. **Отсутствие прикладного слоя** (Domain/Outbox/дедупликация, безопасное хранение секретов, стратегия фоновой работы iOS, Capability Negotiation против реального Open OSCAR Server).

---

## 2. Сильные стороны исходного документа (что сохраняем)

- **Чёткое понимание структуры OSCAR:** слои `FLAP → SNAC → TLV`, поддержка обеих схем авторизации (`BUCP MD5` + `FLAP Roasted`), понимание little-endian нюанса ICQ Meta (`0x0015`).
- **Декодирование кириллицы:** правильная стратегия отправки в `UTF-16BE` и каскадного декодирования входящих `UTF-16BE → UTF-8 → CP1251`.
- **Разделение ядра протокола и оболочки:** идея тестировать и отлаживать `oscar-core` прямо с ПК без эмулятора Android — абсолютно верна.
- **Сильная UX-концепция:** аккуратная интеграция ретро-фич (группы SSI как папки, X-статусы, бейджи Capabilities, панель Колобков, «лаборатория протокола» в настройках) в чистый современный интерфейс.

---

## 3. Критические архитектурные замечания

### 3.1. Блокеры кроссплатформенности (Android → Windows / macOS / iOS)

| Проблема в черновике | Почему это критично | Целевое архитектурное решение |
| :--- | :--- | :--- |
| `oscar-core` на Kotlin/JVM с `java.io.*`, `java.nio.*`, `java.nio.charset.Charset` | На **iOS (Kotlin/Native)** классы `java.*` отсутствуют. Придётся переписывать весь протокольный и бинарный слой с нуля. | Делать `oscar-core` модулем **Kotlin Multiplatform (`commonMain`)** на чистом Kotlin + `kotlinx-io`, без единого `java.*` импорта. |
| Кодировка `Windows-1251` через JVM `Charset` | На iOS нет JVM `Charset.forName("windows-1251")`. | Написать детерминированный **pure-Kotlin CP1251 кодек** (таблица 128 кодовых точек `0x80..0xFF`) в `commonMain`. |
| Прямая работа с `DataInputStream`/`DataOutputStream` в протоколе | Привязка к блокирующему JVM I/O; невозможность использовать TLS на iOS (причём `ktor-network-tls` на Kotlin/Native / iOS не поддерживает TLS-сессии в рантайме). | Выделить абстракцию `OscarTransport` (`suspend` read/write/close, plain TCP + TLS). `actual`: JVM (`SSLSocket`/NIO) для Android & Desktop, `Network.framework` (`NWConnection`) для iOS. |
| Android-only `Jetpack Compose` + Android-only `Room` | При переносе на Desktop и iOS придётся дублировать БД и UI. | Использовать **Compose Multiplatform (CMP)** + **Room KMP** (или SQLDelight) в `commonMain`. С первого дня заложить `WindowSizeClass` (1-pane для мобильных, 2-pane master-detail для Windows/macOS). |
| Ставка только на `ForegroundService` для удержания сокета | На **iOS** постоянный фоновый TCP-сокет невозможен (система усыпляет процесс через ~30 сек; VoIP-пуши для чатов запрещены App Store). | Разделить транспортный режим на `PersistentSocketMode` (Desktop, Android с ForegroundService) и `FastResumeMode` (iOS, Android в battery-saver): мгновенный reconnect, дифф-синхронизация SSI по timestamp/count, выгрузка оффлайн-сообщений. В перспективе — опциональный Push-Gateway/Bouncer. |

### 3.2. Протокольные ошибки и критические пробелы OSCAR

1. **Неверный дефолтный адрес и TLS для `jimm.online`:**
   - В черновике: `host = "jimm.online"`, `port = 5190`, `useTls = false`.
   - Фактические параметры `jimm.online` (Open OSCAR Server): **`icq.jimm.online`**, порт **`5193` (TLS)** и **`5190` (plain TCP)**. По умолчанию в современном клиенте должен стоять `icq.jimm.online:5193` с `useTls = true` (и переключением на `5190` без TLS при необходимости).
2. **Критическая ошибка в стартовом коде `SnacPacket.parse` (перепутаны биты флагов):**
   - В коде проверяется `if ((flags and 0x0001) != 0)` для пропуска опционального блока TLV.
   - По спецификации OSCAR:
     - **`0x8000`** (`OPT_TLV_PRESENT`) — перед телом SNAC присутствует LTLV-блок;
     - **`0x0001`** (`MORE_REPLIES_FOLLOW`) — ответ фрагментирован на несколько SNAC-пакетов с одним `requestId` (типично для SSI-ростера и результатов поиска).
   - Текущий код гарантированно сломает чтение больших списков контактов и не обработает реальный `0x8000`.
3. **Баги в `FlapFrame`, `Tlv` и I/O стартового кода:**
   - `data class FlapFrame/SnacPacket/Tlv` содержат `ByteArray` без переопределения `equals()`/`hashCode()` → сломанные тесты и ложные обновления `StateFlow`.
   - `FlapFrame.writeTo`: нет проверки `payload.size <= 0xFFFF`, нет потокобезопасной сериализации записей и инкремента `sequence` → при конкурентной записи (keep-alive + сообщение + ACK) TCP-поток будет повреждён.
   - `FlapFrame.readFrom`: блокирующий `readFully` без таймаутов и отмены корутин зависнет на «полуоткрытом» (half-open) мобильном сокете при переходе Wi-Fi ↔ LTE.
   - `Tlv.asUShort()` падает с исключением, если `value.size < 2` (любой некорректный пакет убьёт сессию).
4. **Отсутствует Rate Limiter (`SNAC 0x0001/0x0007` и `0x0001/0x000A`):**
   - OSCAR жёстко лимитирует скорость отправки команд по 5 rate-классам. Без клиентского троттлера при массовой загрузке аватаров/анкет/X-статусов сервер разорвёт сессию.
5. **Отсутствует модель множественных соединений:**
   - В OSCAR помимо перехода `Authorizer → BOS` вторичные сервисы (например, `BART 0x0010`) выдаются через `SNAC 0x0001/0x0004` как отдельный `host:port + cookie`. Нужен `ConnectionManager`, а не один сокет.
   - При TLS-входе нужно предусмотреть политику BOS-редиректа (если сервер вернёт хост/порт для plain или TLS).
6. **Переоценка серверных возможностей (`jimm.online` / Open OSCAR Server):**
   - Open OSCAR Server отлично поддерживает базовый ICQ, SSI, BART и оффлайн-сообщения, но **OFT2-прокси, «Всевидящее око» и часть нестандартных X-статусов/invisible-проб** зависят от конкретной версии/сборки сервера и часто не поддерживаются.
   - Необходим **Этап 0 (Protocol Discovery)**: снять живой лог поддерживаемых семейств (`SNAC 0x0001/0x0003`) с `icq.jimm.online` и реализовать мягкую деградацию фич (Feature Flags по возможностям сервера).

### 3.3. Пробелы уровня приложения, данных и безопасности

1. **Нет Domain-слоя и Outbox-очереди:**
   - Отправка сообщения при потере связи не должна пропадать: нужен локальный `Outbox` (`PENDING_LOCAL → SENDING → SERVER_ACK → DELIVERED / FAILED`) с дедупликацией по 8-байтовому `icbmCookie`.
2. **Нет мультиаккаунтности в схеме БД:**
   - Добавление поля `accountId` во все сущности БД на старте почти ничего не стоит, но избавляет от болезненной миграции при подключении второго UIN или тестового сервера.
3. **Безопасность и приватность не проработаны:**
   - Не указано хранилище паролей (нужен `SecretStore`: Android Keystore, iOS/macOS Keychain, Windows DPAPI/Credential Manager).
   - Сниффер `lab/` при неосторожной реализации залогирует пароли и auth cookies — обязательна редакция (маскирование) чувствительных TLV.
   - Парсер должен защищаться от DoS/OOM, XML-инъекций в X-статусах и path traversal в именах файлов OFT2.
   - Для будущего OTR/E2E сразу нужна точка расширения `MessageTransformPipeline` в ICBM-слое.
4. **Несогласованность дизайн-токенов внутри черновика:**
   - Цвета в разделе 1 (`#FFFFFF`, `#E3F9EB`, `#F1F3F5`, `#1E242C`) отличаются от кода `MessengerPalette` в разделе 4B (`#F4F6F8`, `#E2F8EA`, `#FFFFFF`, `#1D232B`). Требуется единый модуль `ui-designsystem`.

---

## 4. Рекомендуемая целевая архитектура (KMP + CMP)

```text
JimmNext/
├── AGENTS.md
├── docs/
│   ├── ARCHITECTURE_REVIEW.md
│   ├── PROJECT_PLAN.md
│   └── adr/                        # Architecture Decision Records
├── history/                        # Полный лог диалогов и STATE.md для переноса
├── docker/                         # Локальный Open OSCAR Server для dev/CI
├── core/
│   ├── oscar-core/                 # Pure KMP (commonMain): FLAP/SNAC/TLV, CP1251/UTF16BE,
│   │                               # RateLimiter, FSM, Auth (BUCP/Roasted), Handlers,
│   │                               # MessageTransformPipeline, RedactedPacketTap
│   ├── domain/                     # Pure KMP: модели, UseCases, Outbox, Antispam, Capabilities DB
│   ├── data/                       # KMP: Room KMP (SQLite), репозитории, кэш BART/SSI
│   └── platform/                   # KMP expect/actual: OscarTransport (TCP+TLS), SecretStore,
│                                   # NetworkMonitor, Notifier, Clock/Logger
├── ui/
│   ├── designsystem/               # Compose Multiplatform: единая палитра Telegram × ICQ New,
│   │                               # типографика, иконки статусов, Колобки
│   └── shared-ui/                  # Compose Multiplatform: адаптивные экраны (Mobile + Desktop)
├── apps/
│   ├── androidApp/                 # Android entry point, ForegroundService(remoteMessaging),
│   │                               # NotificationChannels, Android Keystore
│   ├── desktopApp/                 # Windows / macOS entry point, tray, системные уведомления
│   └── iosApp/                     # SwiftUI wrapper + Compose UIViewController, NWConnection TLS
└── tools/
    └── oscar-cli/                  # Консольная утилита (JVM/Desktop) для Protocol Discovery
                                    # и живого теста подключения к icq.jimm.online
```

Ключевое преимущество `tools/oscar-cli`: уже на первом этапе можно подключиться с ПК к `icq.jimm.online:5193` (и локальному Docker-серверу), снять реальный профиль поддерживаемых SNAC-семейств и отладить вход/SSI/сообщения за секунды — **используя тот же самый KMP-модуль `oscar-core`, который потом поедет в Android, Desktop и iOS**.
