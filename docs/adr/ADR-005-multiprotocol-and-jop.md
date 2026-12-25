# ADR-005: Мультипротокольное ядро (`ProtocolAdapter`), JOP-оверлей, Meta-Contacts и расширение схемы БД

- **Статус:** Принято (стратегический фундамент; инкрементальное внедрение с Этапа 2)
- **Дата:** 2026-12-25
- **Роль:** System Architect
- **Связанные ADR:** [ADR-001](ADR-001-kmp-cmp-architecture.md), [ADR-003](ADR-003-database-outbox.md), [ADR-004](ADR-004-design-system.md)
- **Связанный документ:** [PRODUCT_VISION.md](../PRODUCT_VISION.md)

---

## 1. Контекст

На старте проекта ядро проектировалось вокруг одного протокола OSCAR (`core:oscar-core`), однако в [DomainModels.kt](../../core/domain/src/commonMain/kotlin/dev/jimmnext/domain/DomainModels.kt) уже просочились OSCAR-специфичные поля (`peerUin`, `icbmCookieHex`).

По итогам стратегического анализа ([PRODUCT_VISION.md](../PRODUCT_VISION.md)) утверждён вектор развития JimmNext как **мультипротокольного суверенного мессенджера-хаба** с линейкой транспортов **OSCAR → XMPP → Matrix (+ мосты) → LAN/BLE Mesh → Telegram (TDLib)** и связкой киллер-фич:
1. **Meta-Contacts + Multi-Path Failover**;
2. **Jimm Overlay Protocol (`JOP/1`) + BYOS + P2P-синк**;
3. **Суверенная Локальная Память (`FTS5`, ревизии, теги)**;
4. **Умный Швейцар и Per-Circle Presence**.

Если начать Этап 2 (`core:data` и `ui:shared-ui`), привязав таблицы Room и экраны напрямую к `OscarSession` и `UIN`, последующее добавление XMPP/Matrix/Mesh потребует переписывания БД, репозиториев и половины UI.

---

## 2. Архитектурное решение

### 2.1. Целевая модульная карта (расширение `ADR-001`)

Все новые протокольные модули подчиняются тому же инварианту чистоты `commonMain` (ноль `java.*`/`android.*` в общей логике):

```text
core/
├── protocol-api/         # Pure KMP: ProtocolId, PeerId, ProtocolAdapter, ProtocolCapabilities,
│                         # TransportEvent, RouteHealth, OutboundMessage, DomainMessageEnvelope
├── oscar-core/           # Pure KMP: реализация ProtocolAdapter для OSCAR (уже готов, Этап 1)
├── overlay-jop/          # Pure KMP (v1.5): JOP/1 поверх MessageTransformPipeline (E2E, Edit/Reply/
│                         # Reactions, BYOS AEAD-медиа, P2P-sync, Inline CRDT)
├── protocol-xmpp/        # Pure KMP (v2.0): XMPP (RFC 6120 + MAM + Carbons + OMEMO + HTTP Upload)
├── protocol-matrix/      # Pure KMP (v2.0): Matrix Client-Server API (поддержка mautrix-мостов)
├── protocol-mesh/        # KMP + expect/actual (v2.5): LAN mDNS / Wi-Fi Direct / BLE Mesh (Noise)
├── protocol-telegram/    # Опциональный нативный модуль (v2.5–3.0): TDLib wrapper (Gradle feature flag)
├── domain/               # Pure KMP: MetaContactRouter, FailoverOrchestrator, SovereignVault,
│                         # AttentionGatekeeper, OutboxEngine, Capabilities DB
├── data/                 # KMP: Room KMP + FTS5 + репозитории (не знают о конкретных протоколах!)
└── platform/             # expect/actual: SocketTransport (TCP+TLS), SecretStore, MeshDiscovery, SyncStorage
```

### 2.2. Протокольно-нейтральные контракты (`core:domain` / `core:protocol-api`)

Минимальный набор типов, который закладывается **уже на Этапе 2**:

```kotlin
@JvmInline value class ProtocolId(val value: String) // "oscar", "xmpp", "matrix", "mesh", "telegram"
@JvmInline value class AccountId(val value: String)  // уникальный ID локального аккаунта
@JvmInline value class PersonId(val value: String)   // ID мета-контакта (человека)
@JvmInline value class ClientMessageId(val value: String) // идемпотентный ID (UUIDv7 / 8-byte hex для OSCAR)

data class PeerId(
    val protocolId: ProtocolId,
    val rawAddress: String, // "900900", "alice@jabber.org", "@alice:matrix.org", "mesh:<pubkey>"
)

data class ProtocolCapabilities(
    val supportsEdit: Boolean = false,
    val supportsDelete: Boolean = false,
    val supportsReplies: Boolean = false,
    val supportsReactions: Boolean = false,
    val supportsCloudHistory: Boolean = false,
    val supportsOfflineMedia: Boolean = false,
    val supportsXStatus: Boolean = false,
    val supportsClientFingerprint: Boolean = false,
    val supportsServerPrivacyLists: Boolean = false,
    val supportsNativeE2E: Boolean = false,
    val supportsPacketLab: Boolean = false,
    val maxPlaintextBytes: Int = 4096,
)
```

- **Capability-Driven UI:** компоненты `ui:shared-ui` читают **эффективные возможности чата**: `effectiveCapabilities = transportCapabilities merge jopOverlayCapabilities`. Если поверх OSCAR активен `JOP/1`, чат автоматически получает Edit/Reply/Реакции/E2E/BYOS-медиа без изменения кода UI.
- **Контракт `ProtocolAdapter`:** единый lifecycle (`connect`, `disconnect`, `connectionState: StateFlow`, `events: SharedFlow<TransportEvent>`, `send(OutboundMessage)`, `syncRoster()`, `setPresence(...)`). `OscarSession` адаптируется тонкой обёрткой `OscarProtocolAdapter` без переписывания уже готового `core:oscar-core`.

### 2.3. Meta-Contact Routing & Multi-Path Failover

- Каждый контакт привязывается к сущности `Person` (`person_id`). В v1.0 для нового OSCAR-контакта автоматически создаётся `Person` с 1 маршрутом (`priority = 0`).
- При отправке сообщения `OutboxEngine` выбирает активный маршрут контакта (`person_routes`, отсортированные по `priority` + живой `RouteHealth`).
- **Политика Failover (`FailoverPolicy`):**
  - `STRICT_CHANNEL` — отправлять строго в выбранный канал (по умолчанию для обычных чатов, чтобы не удивлять собеседника);
  - `ASK_ON_FAILURE` — при обрыве/таймауте показать быструю пилюлю *«Отправить через XMPP / OSCAR / Mesh?»*;
  - `AUTO_FAILOVER` — автоматическая перемаршрутизация на следующий живой канал (включается пользователем для близких / критичных контактов).

### 2.4. Контракт `JOP/1` поверх `MessageTransformPipeline`

- `MessageTransformPipeline` работает с `DomainMessageEnvelope` (содержит `accountId`, `peerId`, `clientMessageId`, `body`, `jopFeaturesSupportedByPeer`).
- Если у собеседника **нет** признака поддержки JOP — пайплайн работает как pass-through (чистый текст, 100% совместимость со старыми клиентами).
- Если поддержка подтверждена — `JOP/1` упаковывает компактный версионированный фрейм (Noise/Double Ratchet AEAD), поддерживающий:
  - текстовый payload + Markdown;
  - управляющие события (`EDIT`, `DELETE`, `REPLY`, `REACTION`, `READ_RECEIPT`, `CRDT_PATCH`);
  - дескриптор **BYOS-медиа** (`url`, `sha256`, `aes256GcmKey`, `nonce`, `mime`, `size`, `blurhash`/`waveform` — сам файл всегда хранится на внешнем хранилище в зашифрованном виде!).

### 2.5. Расширение схемы Room KMP (дополнение к `ADR-003`)

Чтобы избежать болезненных миграций на v1.5–v2.0, в схему `core:data` сразу закладываются:

1. **Новые таблицы:**
   - `persons` (`person_id`, `display_name`, `avatar_ref`, `circle_id`, `failover_policy`, `pinned`, `created_at`);
   - `person_routes` (`route_id`, `person_id`, `account_id`, `protocol_id`, `peer_address`, `priority`, `jop_capable`, `last_seen_at`);
   - `messages_fts` (виртуальная таблица `SQLite FTS5`, индексирующая текст сообщений и подписи файлов для мгновенного оффлайн-поиска).
2. **Дополнительные колонки в `messages`:**
   - `person_id`, `protocol_id`, `peer_address` (помимо `account_id` и `conversation_id`);
   - `client_msg_id` (универсальный идемпотентный ключ вместо `icbm_cookie` — для OSCAR хранит 8-байтный hex cookie) и `server_msg_id` (nullable);
   - `reply_to_id` (nullable), `edited_at` (nullable), `deleted_remotely` (boolean);
   - `revision_history_json` (локальный неизменяемый журнал правок/удалений — основа «Суверенной памяти»);
   - `tags_mask` (битовая маска: договорённость / реквизиты / контакт / файл / закладка);
   - `media_manifest_json` (дескрипторы локальных и BYOS-вложений);
   - `jop_version` (nullable int).
3. **Дополнительные колонки в `outbox`:**
   - `deliver_after_ms` (локальная отложенная доставка для любого протокола);
   - `failover_policy`, `attempted_routes_json`.

### 2.6. Изоляция тяжёлых нативных зависимостей (`TDLib`)

- `core:protocol-telegram` (`TDLib`, ~15–25 МБ бинарников) **запрещено** делать жёсткой зависимостью базовых модулей `core:domain`, `core:data` или `ui:shared-ui`.
- Подключение управляется Gradle-флагом / build flavor (`jimmnextLite` — pure KMP: OSCAR + XMPP + Matrix + Mesh; `jimmnextFull` — + `TDLib`). Это защищает скорость сборки, вес APK/установщика и бюджет памяти из `ADR-004`.

---

## 3. Инварианты безопасности

1. **Секреты вне SQLite:** приватные ключи JOP/OMEMO, токены Matrix/Telegram, пароли OSCAR/XMPP и ключи BYOS хранятся только в платформенном `SecretStore` (Android Keystore, Windows DPAPI/Credential Manager, macOS/iOS Keychain).
2. **Zero-Knowledge BYOS:** в любое внешнее хранилище (S3/MinIO/WebDAV/IPFS/Relay) загружаются исключительно зашифрованные на клиенте AEAD-блобы (`AES-256-GCM` / `XChaCha20-Poly1305`) с одноразовым ключом на файл.
3. **Аутентифицированный Mesh:** LAN/BLE Mesh не допускает анонимного подмеса сообщений — обмен идёт только между криптографически подтверждёнными узлами (Ed25519 / QR-верификация отпечатка).
4. **Локальная приватность «Суверенной памяти»:** сохранение истории ревизий (против «удалить у обоих») — **явно настраиваемая пользовательская опция** (с прозрачным индикатором в UI и возможностью мгновенного полного стирания чата локально).

---

## 4. Последствия

- **Плюсы:**
  - Ноль переписывания БД и UI при переходе от OSCAR v1.0 к JOP v1.5 и мультипротокольному хабу v2.0+.
  - Текущая разработка Этапа 2 не замедляется: `core:oscar-core` не требует переделки, достаточно ~1 часа на очистку имён в `core:domain` и правильную схему таблиц Room.
  - Базовая сборка остаётся сверхлёгкой и молниеносной.
- **Минусы / компромиссы:**
  - Небольшое увеличение числа полей в таблицах Room на старте (полностью окупается отсутствием сложных миграций).
  - Необходимость поддерживать дисциплину `ProtocolCapabilities` в UI (никакого хардкода OSCAR в экранах).
