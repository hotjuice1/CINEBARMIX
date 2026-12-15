# P0 · DEC-005-R01 · 15.12.2026 МСК

[Решение №005](https://github.com/hotjuice1/CINEBARMIX/blob/team/knowledge/docs/team/COORDINATOR.md) · OWNER_APPROVAL APPROVED. Заменяет незавершённое №004. [Draft PR №1](https://github.com/hotjuice1/CINEBARMIX/pull/1) feature/playback → develop. Не сливать. P0 не принят, P1 заблокирован.

[Исходная реализация b507824](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49394953872), [контрольная точка fc2d491](https://github.com/hotjuice1/CINEBARMIX/tree/fc2d491f6298c41b77ef0ec8565f7e48b0ddf96b). [Подробности проверки](docs/DEC005.md). Единственный вариант — Kotlin и Compose Compiler 2.4.21, AGP 8.13.2, R8 9.1.57, Gradle 8.14.9, Room 2.8.5, kapt. applicationId, minSdk 26, targetSdk 34 и БД v1 сохранены. Дизайн, Media3, Compose BOM, каталог и Rating Engine не менялись.

[Строгая сборка fbe3bf7](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49487904450) — 43 JVM PASS, один пропуск, Lint и APK PASS, OSV 0 из 478, включая 12 конфигураций UTP. [Сборки e51ffb9](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49488823922) проверены [на a5e25b0](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49489808696) после сбоя подготовки тестового ключа. Открытие и повторное чтение копии прежней базы, обновление записей, управление, три отказа и UHD функционально прошли. Цель холодного запуска и плавность на эмуляторе не достигнуты.

Далее сверить HEAD и merge SHA, обязательные jobs и хеши двух независимых APK. Актуальные результаты после публикации фиксировать в PR. Нужны [подпись владельца](docs/BUILD.md), обновление без потери данных, [TCL Q7D](docs/TV_CHECK.md) и независимая инкрементальная приёмка. Старую установку не удалять. Рейтинги заморожены, Wikidata резерв с ограничениями покрытия и свежести.
