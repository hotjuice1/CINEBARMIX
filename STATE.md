# P0 BLOCKER RESOLUTION · DEC-003-R01

[Решение №003](https://github.com/hotjuice1/CINEBARMIX/blob/34e313be67521b65800669e9fde55898ab86e6f4/docs/team/COORDINATOR.md) · OWNER_APPROVAL APPROVED · feature/playback → [Draft PR №1](https://github.com/hotjuice1/CINEBARMIX/pull/1). P0 не принят. Не сливать. P1 закрыт.

## 15.12.2026 МСК · последняя проверенная реализация

[HEAD bde7fb3cca0305b9e7a9c4a4c76e55550748c758](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391544373) и [PR merge cd0d6ca082f6accd203305506bcb524bcce7a602](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391561954). Обе проверки завершены. verify и tv PASS, security FAIL. Следующий коммит фиксирует только доказательства. Текущий merge и его CI смотреть в PR №1.

- Строгий Gradle, Gitleaks, Lint, assembleDebug прошли. JVM 43 прошли, один пропуск. AUD-011 устранён, три SHA-256 SLF4J 1.7.36 сверены с Maven Central. [Тестовый APK PR](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391561954/artifacts/16808397863) 0.1.0-dev, код 1054, SHA-256 скачанного APK f71b88814c638a186e0d70fe162df64ca1e67731ee2fe2bfb173c47f8957c3ad. Не допущен к финальному испытанию.
- [OSV](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391561954/job/152021707620) 63 → 9 → 1. Из 401 координаты 104 только в метаданных. Области с пересечениями — runtime 113, plugin 152, test 139, build 184. Ошибок охвата 0. Остался только GHSA-r937-wjx7-w2jp в Kotlin Gradle Plugin 1.9.24 через kapt. [Пути и применимость](docs/OSV_P0.md). Исключений нет. Кеш сборки отключён. Риск не принят.
- [TV PR](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391561954/job/152021707648) — UHD 3840 × 2160. Запуск 8164 мс при цели ≤3000, TTFF 2967 мс. За 33516 мс позиция +14184, rendered +92, dropped +281, 2,74 FPS, отношение 0,423. Плавность не подтверждена. Пульт, пауза, перемотка и фокус прошли.
- [TV push](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391544373/job/152021924885) — в обычном APK первый кадр UHD, POSITION_STALLED на 8393 мс, второй источник 1080p с 8393 мс, кадр и продвижение подтверждены. Замер Full HD за 32728 мс — позиция +27808, rendered +203, dropped +672. Отдельно в com.cinebarmix.probe на PR прошли три перехода на второе зеркало после остановки чтения, имитации замершего счётчика при движущейся позиции и сетевого отказа. Позиции 8172, 29468, 36492 мс.
- UPDATE PASS 1054 → 1055 в одном CI, закладка 18516 мс. На [b08bc09](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49388744682) SHA-256 сертификатов APK v2 двух независимых сборок различались. Push 3bb78abb734131899b9a63f809ceb10b88ad0eea36d4745e9591788f4c3c3358, PR 3fc225166443e7f42c9e5b55c7083f40ce4c6efefb888824346bd13594fdd983.
- Далее согласовать миграцию Kotlin/AGP/Compose либо оценку риска с координатором и владельцем. Нужна [подпись владельца](docs/BUILD.md) и проверка двух независимых сборок без потери данных. Старую установку не удалять. После технического допуска — [TCL Q7D](docs/TV_CHECK.md) и независимая инкрементальная приёмка. До устранения блокеров сигнал завершения не выдавать.

## Историческая база 0ca06a8beff078534ab04da37416402ff007e4cf

[CI и APK](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49329797947/artifacts/16775273946) SHA-256 `bd2a104936814539777b55f95ad5405ae1df0aef751d90ee69b2ffeced1af899`. Smoke истекает 17.12.2026. JVM, Lint, APK и TV прошли. Старт 4293 мс, UHD AVC avc1.640033, 4 → 14 → 4 с. Паузы 4164/8328 мс, rendered 37/63, dropped 35/59, между ними перемотка. Плавность не подтверждена.

## Ограничения

Рейтинги заморожены. Wikidata остаётся резервом, срезы могут устареть, покрытие неполное. 26 детерминированных тестов зелёные. Сетевая проверка приложения пропущена из-за пустого результата, отдельная проверка API подтвердила присутствие утверждений. Не считать это подтверждением работы рейтингов на устройстве.
