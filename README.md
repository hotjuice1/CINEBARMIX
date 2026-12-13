# CINEBARMIX

Android TV · Kotlin · Compose · Room · Media3

Ветка разработки содержит демонстрационный каталог и Rating Engine. На странице фильма видны независимые оценки с доступными датами среза. Отсутствующие значения обозначены прочерком. Из семи карточек только Big Buck Bunny имеет тестовый источник видео.

- [Требования к рейтингам](PRODUCT_SPEC.md#32-rating-engine--обязательные-требования-для-фильмов-и-сериалов)
- [Источники, формат и ограничения](docs/PROVIDERS.md)
- [Состояние проверки](STATE.md)
- [Карта кода](SYSTEM.md)

Сборка требует JDK 17, Android SDK 34 и доступа к репозиториям Maven и Google. В Windows выполнить `gradlew.bat testDebugUnitTest assembleDebug lintDebug`, в Linux — `./gradlew testDebugUnitTest assembleDebug lintDebug`. APK создаётся в `app/build/outputs/apk/debug/`. Установить на Android TV через `adb install -r app/build/outputs/apk/debug/app-debug.apk` при уже настроенной отладке.

Управление стрелками, ОК и «Назад». В «Фильтры и сортировка» выбираются минимальные оценки, источник и порядок. Для проверки офлайн-режима после появления рейтингов повторно открыть приложение без сети.

Big Buck Bunny © 2008 Blender Foundation / [www.bigbuckbunny.org](https://peach.blender.org/about/) · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Данные [Wikidata](https://www.wikidata.org/wiki/Wikidata:Licensing) · CC0.
