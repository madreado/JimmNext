# ADR-003: Локальная база данных (Room KMP vs SQLDelight), схема `accountId` и Outbox

- **Статус:** Принято
- **Дата:** 2026-12-25
- **Роль:** System Architect

## Контекст
Клиент должен хранить историю переписки, кэш SSI-ростера (группы, контакты, списки приватности, timestamp/itemCount), метаданные кэша BART-аватаров и исходящую очередь сообщений (Outbox) на Android, Desktop (Windows/macOS) и iOS.

## Решение
1. Выбираем **Room KMP (Room 3.x / 2.7+ с `BundledSQLiteDriver`)** в модуле `core:data` (`commonMain`), т.к. Room стал полноценным стабильным KMP-решением, естественно сочетается с Kotlin Coroutines `Flow`, KSP и Android-экосистемой из исходного проектирования, при этом полностью работает на Desktop (JVM) и iOS (Native) без дублирования кода. *(Запасной вариант: SQLDelight — изолирован за интерфейсами репозиториев в `core:domain`, поэтому смена движка БД не затрагивает UI и `oscar-core`.)*
2. **Обязательные архитектурные требования к схеме с v1:**
   - Каждая таблица (`contacts`, `groups`, `conversations`, `messages`, `outbox`, `bart_cache`) содержит колонку `account_id` — нулевая стоимость миграции при включении мультиаккаунтности.
   - Сообщения содержат `icbm_cookie` (8 байт / hex) для идемпотентной дедупликации и сопоставления серверных/клиентских ACK.
   - Исходящие сообщения проходят через таблицу/состояние `Outbox`: `PENDING_LOCAL → SENDING → SERVER_ACK → DELIVERED / FAILED`.
3. Секреты (пароли, auth cookies) **запрещено** хранить в SQLite — они живут только в платформенном `SecretStore` (Android Keystore, Windows Credential Manager/DPAPI, macOS/iOS Keychain).

## Последствия
- **Плюсы:** единая схема и запросы для всех платформ, гарантированная доставка из Outbox после потери сети, готовая мультиаккаунтность.
- **Минусы:** требуется настройка KSP для KMP-таргетов в Gradle.
