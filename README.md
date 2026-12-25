# JimmNext — Modern Multiplatform OSCAR / ICQ Client

**JimmNext** — современный, минималистичный кроссплатформенный клиент протокола **OSCAR (ICQ)** в эстетике *Telegram × ICQ New* со всеми классическими возможностями Jimm/QIP (X-статусы, Capabilities, аватары BART, Колобки, антиспам, «Лаборатория протокола»).

- **Сервер по умолчанию:** `icq.jimm.online` (`5193` TLS / `5190` plain TCP, Open OSCAR Server) + поддержка локального Open OSCAR Server и произвольных OSCAR-серверов.
- **Стек:** Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP) + Coroutines/Flow + чистый `commonMain` без `java.*` зависимостей.
- **Целевые платформы:** Android (приоритет v1.0) → Desktop Windows / macOS → iOS.

---

## Архитектура репозитория

```text
JimmNext/
├── AGENTS.md                  # Единые правила, роли и протокол разработки для AI-агентов и разработчиков
├── docs/
│   ├── ARCHITECTURE_REVIEW.md # Системный архитектурный аудит
│   ├── PROJECT_PLAN.md        # Дорожная карта (Этапы 0–6)
│   ├── JIMM_ONLINE_CAPABILITIES.md # Матрица проверенных возможностей icq.jimm.online
│   └── adr/                   # Architecture Decision Records (ADR-001..004)
├── history/                   # Журнал диалогов по датам и STATE.md для бесшовного переноса контекста
├── docker/                    # Локальный Docker-стенд Open OSCAR Server для dev/CI
├── core/
│   ├── oscar-core/            # Pure KMP (commonMain): FLAP/SNAC/TLV, CP1251/UTF-16BE, BUCP/Roasted, RedactedPacketTap
│   ├── platform/              # KMP expect/actual: OscarTransport (JVM SSLSocket/TCP + iOS Network.framework)
│   └── domain/                # Pure KMP: доменные контракты, AccountId, Outbox, MessageTransformPipeline
└── tools/
    └── oscar-cli/             # Консольный инструмент Protocol Discovery и живого тестирования OSCAR
```

---

## Быстрый старт (JVM / ПК)

Требуется **JDK 21** (Gradle Wrapper встроен в репозиторий).

### 1. Проверка чистоты KMP и запуск unit-тестов

```bash
# Windows
.\gradlew.bat verifyCommonMainPurity :core:oscar-core:jvmTest

# macOS / Linux
./gradlew verifyCommonMainPurity :core:oscar-core:jvmTest
```

### 2. Живой зонд `icq.jimm.online:5193` (TLS) без ввода пароля

```bash
.\gradlew.bat :tools:oscar-cli:run --args="probe --host icq.jimm.online --port 5193 --tls"
```

### 3. Protocol Discovery на BOS (с тестовым UIN)

Учётные данные передаются **только через переменные окружения** (не сохраняются в аргументах и истории):

```powershell
$env:OSCAR_UIN="YOUR_TEST_UIN"
$env:OSCAR_PASSWORD="YOUR_TEST_PASSWORD"
.\gradlew.bat :tools:oscar-cli:run --args="discover --host icq.jimm.online --port 5193 --tls"
```

---

## Безопасность

- Трафик к `icq.jimm.online:5193` по умолчанию защищён TLS 1.2+.
- Встроенный перехватчик `RedactedPacketTap` автоматически маскирует TLV паролей (`0x0002`, `0x0025`) и auth cookies (`0x0006`).
- Секретные ключи, пароли и локальные файлы окружения исключены в `.gitignore`.
