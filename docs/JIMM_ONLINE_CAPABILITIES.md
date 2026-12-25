# Protocol Discovery: `icq.jimm.online` (Open OSCAR Server)

**Дата последней проверки:** 2026-12-25  
**Статус:** Частично проверено (транспорт, TLS, FLAP HELLO, BUCP Challenge) — требуется живой логин тестовым UIN для снятия `SNAC 0x0001/0x0003` (список поддерживаемых семейств на BOS).

---

## 1. Проверенные факты (Live Network Probes)

| Параметр | Значение (проверено) | Примечания |
| :--- | :--- | :--- |
| **DNS Hostname** | `icq.jimm.online` → `91.219.62.79` | Используется как хост по умолчанию вместо `jimm.online`. |
| **Plain TCP порт** | `5190` — **ДОСТУПЕН** | Возвращает FLAP HELLO сразу после TCP connect. |
| **TLS порт** | `5193` — **ДОСТУПЕН (рекомендуемый дефолт)** | TLS 1.2, `Aes256`, валидный сертификат Let's Encrypt (`CN=icq.jimm.online`, `Issuer=CN=YE1, O=Let's Encrypt, C=US`). |
| **Server FLAP HELLO** | `2A 01 00 64 00 04 00 00 00 01` | Channel `0x01`, `seq=100` (`0x0064`), FLAP version `1`. Стартовый `seq=100` характерен для **Open OSCAR Server** (`mk6i/open-oscar-server`). |
| **BUCP MD5 Auth (`0x0017`)** | **ПОДДЕРЖИВАЕТСЯ** | На `FLAP v1` + `SNAC 0x0017/0x0006` (TLV `0x0001` UIN + пустые `0x004B`/`0x005A`) сервер ответил `SNAC 0x0017/0x0007` с 36-байтовым ASCII UUID challenge key (`00 24 <uuid>`). |

### Golden Hex-фикстуры (сняты вживую 2026-12-25)

- **Server FLAP HELLO (`5190` и `5193`):**
  ```text
  2A 01 00 64 00 04 00 00 00 01
  ```
- **Server BUCP Challenge Response (`SNAC 0x0017/0x0007`, `reqId=1`, `flags=0x0000`):**
  ```text
  00 17 00 07 00 00 00 00 00 01 00 24
  64 35 65 62 65 39 39 35 2D 33 65 30 61 2D 34 35
  39 30 2D 39 65 61 38 2D 62 30 62 64 34 63 64 66
  30 65 37 35
  ```
  *(ASCII key: `d5ebe995-3e0a-4590-9ea8-b0bd4cdf0e75`, одноразовый challenge для тестового зонда)*

---

## 2. Непроверенные гипотезы (заполнить после входа тестовым UIN через `tools/oscar-cli`)

- [ ] **BOS Redirect при TLS (`5193`):** какой `host:port` приходит в `TLV 0x0005` при ответе `SNAC 0x0017/0x0003` — TLS-порт (`5193` / отдельный TLS BOS) или plain TCP?
- [ ] **FLAP Roasted Auth (Channel 1):** поддерживается ли на `icq.jimm.online` параллельно с BUCP (для fallback)?
- [ ] **Список семейств BOS (`SNAC 0x0001/0x0003` Host Online):** какие именно foodgroups объявляет сервер (`0x0001`, `0x0002`, `0x0003`, `0x0004`, `0x0009`, `0x000B`, `0x0010` BART, `0x0013` SSI, `0x0015` ICQ Meta)?
- [ ] **Rate Limits (`SNAC 0x0001/0x0007`):** фактические параметры 5 rate-классов.
- [ ] **BART (`0x0010`):** отдельный сокет через `0x0001/0x0004` или на том же BOS?
- [ ] **X-Statuses & ICBM Channel 2:** пропускает ли сервер XML-запросы X-статусов и «Всевидящее око»?
- [ ] **OFT2 Proxy:** доступен ли серверный прокси передачи файлов?
- [ ] **Оффлайн-сообщения (`0x0015` / `0x0004`):** точный формат доставки оффлайн-очереди.
