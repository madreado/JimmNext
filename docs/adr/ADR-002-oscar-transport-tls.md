# ADR-002: Абстракция сетевого транспорта (`OscarTransport`) и стратегия TLS / BOS-редиректа

- **Статус:** Принято
- **Дата:** 2026-12-25
- **Роль:** System Architect

## Контекст
OSCAR работает поверх raw TCP-сокетов (plain TCP на `:5190` или TLS-обёртка на `:5193` у `icq.jimm.online`), использует перенаправление `Authorizer → BOS` и вторичные сервисные соединения (например, `BART 0x0010`). При этом библиотека `ktor-network-tls` на Kotlin/Native (iOS) не поддерживает raw TLS-сессии в рантайме и падает с `IllegalStateException`.

## Решение
1. Выделяем в `core:oscar-core` (или `core:platform`) единый корутинный интерфейс:
   - `OscarTransportFactory.connect(host, port, tlsConfig, connectTimeoutMs): OscarTransport`
   - `OscarTransport`: `suspend fun readFully(buffer, offset, length)`, `suspend fun writeAll(bytes)`, `suspend fun close()`, `val isOpen: Boolean`, поддержка отмены корутин и `readTimeoutMs`.
2. Платформенные реализации (`actual`):
   - **JVM (Android + Desktop + `oscar-cli`):** `java.net.Socket` / `javax.net.ssl.SSLSocketFactory` на `Dispatchers.IO` с закрытием сокета при отмене корутины (предотвращение зависания half-open соединений).
   - **iOS (`iosMain`):** нативный `Network.framework` (`NWConnection` с `nw_parameters_create_secure_tcp` / `nw_parameters_create_insecure_tcp`).
3. **Политика TLS при BOS-редиректе:**
   - Дефолтный профиль `icq.jimm.online`: `port = 5193`, `useTls = true`.
   - При получении `BOS_ADDRESS` (`TLV 0x0005`) во время редиректа вводится `TlsRedirectPolicy` (`INHERIT_FROM_PROFILE` / `FOLLOW_PORT_HEURISTIC` / `FORCE_TLS`), конкретное поведение `icq.jimm.online` верифицируется на Этапе 0 (Protocol Discovery).
4. **Потокобезопасность FLAP:** вся запись в `OscarTransport` инкапсулирована в единый последовательный `FlapWriter` (`Channel<FlapFrame>`) с монотонным 16-битным `sequence`.

## Последствия
- **Плюсы:** одинаковая работа TLS на Android, Windows, macOS и iOS; простота подмены транспорта на in-memory `FakeOscarTransport` в unit-тестах.
- **Минусы:** требуется поддержка двух платформенных `actual`-реализаций транспорта (JVM и Apple `Network.framework`).
