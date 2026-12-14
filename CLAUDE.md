# Razdeli

Децентрализованное Android-приложение (Local-First, без бэкенда) для совместного учёта общих чеков, балансов и очереди оплаты.

## Архитектура
- Полная спецификация: `docs/architecture.md`
- Интерактивный HTML-прототип UI: `prototype/index.html`
- Модули Gradle:
  - `:core:domain` — чистый Kotlin JVM (без Android SDK): деньги в копейках (`Long`), метод Гамильтона, CRDT-лог событий (`Hlc`, `GroupEvent`, `GroupStateReducer`), расчёт балансов и минимума переводов, криптография (`Ed25519` + `AES-256-GCM`), упаковка `SyncBundle` (CBOR + deflate) и кодирование Base45 / мульти-QR.
  - `:app` — Jetpack Compose + Material 3 + Navigation 3.

## Жёсткие инварианты
- Все денежные суммы хранятся строго в целых копейках (`Long`), количества товаров — в тысячных долях (`Int`, `1000 = 1 шт`). `Float`/`Double` для денег запрещены.
- Деление сумм на доли выполняется детерминированно по методу Гамильтона с разрешением ничьих через `SHA-256(salt + ":" + memberId)`, чтобы на всех устройствах результат совпадал до копейки.
- Все операции CRDT-лога (`GroupStateReducer`) коммутативны, ассоциативны и идемпотентны.
- Без серверного бэкенда и без обязательной LLM: офлайн-OCR через PaddleOCR (ONNX) + QR ФНС + эвристика; синхронизация через `SyncBundle` в 2 каналах — основной **«Рядом»** (Android Nearby Connections `P2P_STAR`, где плательщик становится временным хостом) и резервный **файл `.razdeli`** (Quick Share / мессенджеры).
- UI выполняется в дизайн-системе в стиле **Linear** (слоистый тёмный `#08090A` / `#0F1012` / `#15161A` по умолчанию, акцент `#5E6AD2`, тонкие 1px границы, моноширинные коды и чистые SVG-иконки).

## Сборка и тесты (macOS Apple Silicon)
```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew :core:domain:test
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
