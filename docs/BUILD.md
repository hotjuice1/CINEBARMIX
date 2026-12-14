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

Для проверки обновления в одном задании используются versionCode 1000 + 2 × GITHUB_RUN_NUMBER и следующий за ним номер. Эмулятор сравнивает позицию в SharedPreferences после установки второй поверх первой. Для обновлений между запусками владелец должен обеспечить постоянный тестовый ключ в защищённом хранилище. Не давать PR доступ к ключу. Существующую подпись нельзя воспроизвести без исходного ключа. Не удалять данные при несовпадении.

### Постоянная тестовая подпись владельца

На доверенном Windows-ПК с Python 3, JAVA_HOME (JDK 17), ANDROID_HOME и Build Tools 34.0.0 после технического допуска выполнить одну команду для проверенного APK. Работать из проверенной копии, без доступа недоверенных процессов к профилю.

```powershell
python tools/owner-sign.py .\app-debug.apk "SHA256_из_проверенного_CI"
```

Заменить последний аргумент фактической суммой. Keytool создаёт тестовый PKCS12 в %LOCALAPPDATA%\CINEBARMIX\test-signing. Пароль задаётся локально интерактивно. Защитить профиль и зашифрованную резервную копию ключа. Не отправлять ключ и пароль в чат или GitHub. Скрипт проверяет ID, отпечаток и увеличение versionCode, оставляет подписанный APK и JSON с хешами, ничего не устанавливает. Для следующего независимого запуска повторить с его APK и суммой. Хеши APK различаются, сертификаты должны совпадать.

При несовместимой прежней подписи сохранить установку, использовать отдельное чистое тестовое устройство. Для очистки на основном ТВ нужны отдельное согласие и оценка потери данных. Проверить закладку, настройки и локальные оценки после обновления по TV_CHECK.md. Повторный запуск того же номера workflow не повышает версию. Реальный ключ владельца и сохранность данных между разными сборками пока не проверены.
