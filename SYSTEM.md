# Карта проекта

Один Gradle-модуль app. Основной пакет — `app/src/main/java/com/cinebarmix/ratings`.

| Файл | Ответственность |
| --- | --- |
| MainActivity.kt | Демокаталог, обновление при активном экране, запуск плеера по ключу фильма |
| Sources.kt | SmartSourceEngine, ProviderAdapter, список разрешённых потоков, отбор по ID и качеству |
| PlayerActivity.kt | Media3, D-pad, фиксация первого кадра и прогресса, сохранение позиции |
| DeviceCapabilities.kt | MediaCodecList, AVC High, размер при 30 кадрах/с, аппаратный UHD |
| PlayerEngine.kt | Проверка URL, порядок перехода на запасные источники, размеры кадра и PlaybackWatchdog |
| Models.kt | Title, Source, Rating, Filters, RatingProvider и RatingStore |
| RatingEngine.kt | Сначала сохранённые значения, затем пакетные обновления, разрешение совпадений, сортировки и подборки |
| RoomStore.kt | Room и SQLite, ключ titleKey + source, запросы по 900 ключей |
| Providers.kt | Три адаптера, импорт разрешённых NFO и личного IMDb TSV |
| Wikidata.kt | Проекция P444 по P447, сверка внешних ID, объединение запросов |
| RatingScreen.kt | Каталог, диалоги, подборки, поиск и фокус пульта |

Проверки JVM находятся в `app/src/test/java/com/cinebarmix/ratings`. Для запуска см. [README](README.md). Правила доступа к данным собраны в [матрице источников](docs/PROVIDERS.md).
