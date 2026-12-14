# Сборка прототипа Android TV

Нужны JDK 17, Android SDK 34 и доступ к репозиториям зависимостей. В корне проекта выполните `./gradlew testDebugUnitTest assembleDebug lintDebug` (в PowerShell — `.\gradlew.bat testDebugUnitTest assembleDebug lintDebug`). Результат сборки — `app/build/outputs/apk/debug/app-debug.apk`.

## Зависимости на 14.12.2026

| Компонент | [В проекте](../app/build.gradle.kts) | Стабильный выпуск по данным разработчика |
|---|---|---|
| Android Gradle Plugin | 8.3.2 | [9.5.3](https://developer.android.com/build/releases/agp-9-5-0-release-notes) |
| Kotlin (Android и kapt) | 1.9.24 | [2.5.0](https://kotlinlang.org/docs/releases.html#release-history) |
| Media3 (ExoPlayer и UI) | 1.3.1 | [1.11.1](https://developer.android.com/jetpack/androidx/releases/media3) |
| Compose BOM | 2024.06.00 | [2026.12.00](https://developer.android.com/develop/ui/compose/bom) |
| Compose Material3 | Версию задаёт BOM | [1.5.0](https://developer.android.com/jetpack/androidx/releases/compose-material3) |
| Compose for TV | Не подключён | [tv-material 1.1.0 и tv-foundation 1.0.0](https://developer.android.com/jetpack/androidx/releases/tv) |

Для P0 сохраняем текущие версии. [AGP 8.3](https://developer.android.com/build/releases/agp-8-3-0-release-notes) поддерживает API 34 и требует Gradle 8.4 или новее и JDK 17. [Wrapper](../gradle/wrapper/gradle-wrapper.properties) использует Gradle 8.5. Для AGP 9.5 нужен Gradle 9.6.0 или новее. [Compose Compiler 1.5.14 соответствует Kotlin 1.9.24](https://developer.android.com/jetpack/androidx/releases/compose-kotlin). Переход на Kotlin 2.x требует настройки плагина Compose Compiler. Обновления сборки, интерфейса и плеера стоит проверять по отдельности, чтобы установить причину возможных сбоев фокуса или воспроизведения.

## Управление с пульта

В [RatingScreen.kt](../app/src/main/java/com/cinebarmix/ratings/RatingScreen.kt) обычный Material3 задаёт тему, текст и поле ввода. Прототип управляет фокусом через `FocusRequester` и `onFocusChanged`, выделяет кнопки цветом, а карточки рамкой. Этого достаточно для проверки сценария с пультом. Цель по [спецификации](../PRODUCT_SPEC.md) — Compose for TV. При переходе на [TV Material](https://developer.android.com/training/tv/playback/compose) нужно перенести тему и элементы управления вместе, поскольку у двух библиотек разные `MaterialTheme`. Повторно проверить стрелки, ОК, первый кадр и возврат фокуса после «Назад» на эмуляторе и физическом TCL Q7D.

## Манифест

В [AndroidManifest.xml](../app/src/main/AndroidManifest.xml) заданы обязательный `android.software.leanback` и необязательный `android.hardware.touchscreen`. Экспортируемая `MainActivity` принимает `MAIN` с категорией `LEANBACK_LAUNCHER`. Для `android:icon` и `android:banner` указан [общий вектор](../app/src/main/res/drawable/banner.xml) без текста. Перед публикацией подготовить отдельную иконку и [баннер с названием приложения](https://developer.android.com/training/tv/get-started/create) размером 320 × 180 пикселей для xhdpi.

## Проверки P0

Проверить [SHA-256 Gradle 8.5](https://gradle.org/release-checksums/) для wrapper JAR и bin ZIP. Gradle проверяет артефакты по gradle/verification-metadata.xml. При изменении зависимостей сравнить новые хеши с независимым источником до принятия diff. Не регенерировать эталон в обычном CI. Для OSV передаются координаты публичных Maven-компонентов, включая транзитивные и инструменты сборки. При добавлении закрытых компонентов пересмотреть проверку до публикации. Gitleaks сканирует историю HEAD с маскированием.

PR в develop запускает Android на временном merge-коммите. Перед слиянием проверить diff и успешные security, verify и tv на актуальной базе. При смене базы повторить проверку. Защита ветки не включена.

Для проверки обновления в одном задании собираются версии 1 и 2. Эмулятор сравнивает позицию в SharedPreferences после установки второй поверх первой. Для обновлений между запусками владелец должен обеспечить постоянный тестовый ключ в защищённом хранилище. Не давать PR доступ к ключу. Существующую подпись нельзя воспроизвести без исходного ключа. Не удалять данные при несовпадении.

### Постоянная тестовая подпись владельца

Пока общего хранилища CI нет, владелец может подписывать проверенные APK на одном доверенном компьютере через Android SDK Build Tools. Нужен один и тот же защищённый тестовый KeyStore вне репозитория. Не использовать ключ публикации. Пароль вводить только в интерактивном запросе apksigner. Сначала проверить SHA-256 исходного APK по записи CI.

```powershell
apksigner sign --ks "$env:CINEBARMIX_TEST_KEYSTORE" --out cinebarmix-test.apk app-debug.apk
if ($LASTEXITCODE -ne 0) { throw "Signing failed" }
apksigner verify --verbose --print-certs cinebarmix-test.apk
if ($LASTEXITCODE -ne 0) { throw "Verification failed" }
Get-FileHash .\cinebarmix-test.apk -Algorithm SHA256
```

Сохранить отпечаток сертификата SHA-256 первой тестовой версии и сравнивать его перед каждым обновлением. Новый APK имеет собственный хеш. Если подпись уже установленной версии другая, не заменять её и не удалять. Для совместимого обновления использовать `adb install -r cinebarmix-test.apk` и выполнить проверку из TV_CHECK.md. На этом этапе постоянная подпись на TCL не подтверждена.
