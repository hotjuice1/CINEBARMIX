# CINEBARMIX

Android TV · Kotlin · Compose · Room · Media3

Прототип Android TV с семью карточками. Для проверки выберите «Большой Бак» (Big Buck Bunny). Остальные шесть карточек показывают только метаданные. Зрителю не нужны ключи, регистрация и настройки сервера.

На стартовом экране нажмите ↓ дважды, затем ОК для открытия карточки и ещё раз ОК для запуска. При подтверждённом аппаратном AVC High 5.1 доступен 2160p. При неизвестной совместимости UHD, ошибке или остановке позиции на 20 с плеер пробует разрешённые 1080p, если их поддержка не исключена. Стрелки вверх и вниз показывают фактическое разрешение и кодек. ОК ставит видео на паузу и возобновляет просмотр, ← и → перематывают на 10 секунд. «Назад» возвращает к карточке.

- [Установка и проверка на телевизоре](docs/TV_CHECK.md)
- [Проверка версий, манифеста и выбора Compose](docs/BUILD.md)
- [Разрешённые видеоисточники и проверка 2160p](docs/VIDEO_SOURCES.md)

- [Требования к рейтингам](PRODUCT_SPEC.md#32-rating-engine--обязательные-требования-для-фильмов-и-сериалов)
- [Источники, формат и ограничения](docs/PROVIDERS.md)
- [Состояние проверки](STATE.md)
- [Карта кода](SYSTEM.md)

Сборка требует JDK 17, Android SDK 34 и доступа к репозиториям Maven и Google. В Windows выполнить `gradlew.bat testDebugUnitTest assembleDebug lintDebug`, в Linux — `./gradlew testDebugUnitTest assembleDebug lintDebug`. APK создаётся в `app/build/outputs/apk/debug/`. Установить на Android TV через `adb install -r app/build/outputs/apk/debug/app-debug.apk` при уже настроенной отладке.

Управление стрелками, ОК и «Назад». В «Фильтры и сортировка» выбираются минимальные оценки, источник и порядок. Для проверки офлайн-режима после появления рейтингов повторно открыть приложение без сети.

Big Buck Bunny © 2008 Blender Foundation / [www.bigbuckbunny.org](https://peach.blender.org/about/) · [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/). Версия [Sunflower](https://bbb3d.renderfarming.net/) © 2013 Janus B. Kristensen, CC BY 3.0. Данные [Wikidata](https://www.wikidata.org/wiki/Wikidata:Licensing) · CC0.
