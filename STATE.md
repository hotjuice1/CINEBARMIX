# DEC-006-R01 · 15–21 декабря 2026

[Решение №006 и дополнение №006.1](https://github.com/hotjuice1/CINEBARMIX/blob/team/knowledge/docs/team/COORDINATOR.md) согласованы. DEC-005-R01 заменено без сигнала завершения. Изолированная работа до принятия P0. В feature/playback не переносить.

Оба [push](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49492193645) и [PR](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49492201849) завершены успешно. HEAD 25daf3939f512c095b0bf29eaae135cc83fc276c, merge 4bed5cebb865c32c7e0ac8342b4c788cca62e728. Verify, security, tv PASS. OSV 0/478, 43 JVM PASS и один пропуск. Независимая инкрементальная проверка не выявила регрессий миграции. [Пара 1162 и 1164](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49497349951/artifacts/16857214628) готова к локальной подписи. Ожидаются общий сертификат, обновление без потери данных, допуск к TCL, физические испытания, независимая финальная приёмка и решение владельца с координатором. PR №1 не сливать.

## B и C · изолированное испытание

[Каталог 8063dff](https://github.com/hotjuice1/CINEBARMIX/blob/8063dff531f9852b824e555d11d5dc186e723910/docs/VIDEO_SOURCES.md) · [Интерфейс 6bb364b](https://github.com/hotjuice1/CINEBARMIX/tree/6bb364b84459eb236b555fa4a58937a23433ad60) · [Первый прогон](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49535254309). Каталог подключён только в одноразовой копии для CI. Строгая сборка прошла, 46 JVM PASS, один пропуск, Gitleaks PASS, OSV 0/478 без пробелов покрытия, тестовых маркеров не обнаружено. При анализе RatingScreen.kt детектор Compose AutoboxingStateCreationDetector завершился NoSuchElementException. Не отключать Lint.

VK Видео и RUTUBE не прошли допуск. У выбранной копии на Internet Archive условия хостинга ограничивают доступ академическими и исследовательскими целями. Сверить альтернативный хост фильма и права на иллюстрации. Полных метров 0/10. Три короткометражки только для испытаний. У шести карточек нет видео и постеров.

B. Исключена неоткрывшаяся версия 720×405, проверен MOV 1024×576. Шесть файлов из reference-check сохранены локально с атрибуцией в карточках и [источниками](docs/VIDEO_SOURCES.md).

[Проверка 114124e на Android TV](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49539469033/job/152527165025) — MOV 1024×576 показал первый кадр за 2036 мс, позиция продвинулась на 3258 мс, 2 пропуска. [Скриншоты](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49539469033/artifacts/16879468131) показывают все три локальных постера, смену трёх фонов, ряд продолжения после возврата и заглушки для карточек без лицензированных постеров. CatalogTest и сборка прошли. Прогон в целом не прошёл из-за диагностики Compose Lint в C. Для трёх короткометражек есть подтверждение первого кадра и продвижения в разных запусках эмулятора. Регион владельца, звук, весь фильм с титрами и TCL не проверены.

## DEC-006-R01 · №006.2

Контрольная точка B 2da0ba4. Целевое чтение эталона 0df4091. [Разбор](docs/VIDEO_SOURCES.md) RUTUBE, AniLiberty, VK и Sita Sings the Blues. Допуск не расширен, полных метров 0/10. Код и зависимости B не менялись, CI не повторялся.
