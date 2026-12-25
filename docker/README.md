# Локальный Docker-стенд Open OSCAR Server (для разработки и тестов)

Этот стенд позволяет разрабатывать и тестировать `core:oscar-core` и `tools:oscar-cli` **полностью автономно**, не нагружая публичный сервер `icq.jimm.online` и не рискуя блокировкой за частые реконнекты.

## Подготовка образа Open OSCAR Server

Официальный проект `mk6i/open-oscar-server` собирает Docker-образ локально из исходников:

```bash
git clone https://github.com/mk6i/open-oscar-server.git /tmp/open-oscar-server
cd /tmp/open-oscar-server
docker build -t open-oscar-server:local .
```

## Запуск локального стенда

После сборки образа `open-oscar-server:local` запустите из папки `docker/`:

```bash
docker compose up -d
```

- **OSCAR Authorizer / BOS (plain TCP):** `127.0.0.1:5190`
- **Management HTTP API (создание тестовых UIN):** `http://127.0.0.1:8080`

## Создание тестовых UIN через Management API

```bash
# Пример создания тестового пользователя (проверьте актуальный endpoint в вашей версии open-oscar-server)
curl -X POST http://127.0.0.1:8080/user \
  -H "Content-Type: application/json" \
  -d '{"screen_name":"100001","password":"testpass"}'
```

## Важно по безопасности
- Не храните реальные пароли от `icq.jimm.online` в этом каталоге или в `history/`.
- Для интеграционных тестов используйте только одноразовые локальные аккаунты.
