# ADR-001: Кроссплатформенная архитектура (KMP + Compose Multiplatform) и модульные границы

- **Статус:** Принято
- **Дата:** 2026-12-25
- **Роль:** System Architect

## Контекст
Клиент JimmNext разрабатывается сначала под Android (API 26+, целевой Android 14–16), но с обязательным планом портирования на Desktop (Windows, macOS) и iOS. Исходный черновик предполагал Kotlin/JVM модуль `oscar-core` (с `java.io`/`java.nio`) и Android-only приложение, что блокирует перенос кода на iOS (Kotlin/Native).

## Решение
1. Строим проект как единый **Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP)** монорепозиторий с первого дня.
2. Строго разделяем код на слои:
   - `core:oscar-core` — чистый `commonMain` (бинарный протокол FLAP/SNAC/TLV, кодеки, Rate Limiter, FSM, handlers). **Ноль импортов `java.*`, `javax.*`, `android.*`.**
   - `core:domain` — чистый `commonMain` (сущности, UseCases, Outbox, Antispam, база Capabilities).
   - `core:data` — KMP (`commonMain` + платформенные драйверы БД/кэша): локальное хранилище, репозитории синхронизации SSI и сообщений.
   - `core:platform` — `expect/actual` адаптеры (`OscarTransport`, `SecretStore`, `NetworkMonitor`, `PlatformClock`, `PlatformNotifier`).
   - `ui:designsystem` и `ui:shared-ui` — Compose Multiplatform (`commonMain`) с адаптивной сеткой (`WindowSizeClass`: 1-pane Mobile / 2-pane Desktop).
   - `apps:androidApp`, `apps:desktopApp`, `apps:iosApp` — тонкие платформенные оболочки.
   - `tools:oscar-cli` — консольный инструмент для живой отладки протокола и Protocol Discovery с ПК.

## Последствия
- **Плюсы:** >85–90% кода (включая весь протокол, БД и UI) переиспользуется на всех 4 ОС; `oscar-core` тестируется на ПК за секунды.
- **Минусы / компромиссы:** запрет JVM-утилит в `commonMain` требует чистых KMP-реализаций для CP1251, MD5 и `OscarTransport` (`expect/actual`).
