# P0 BLOCKER RESOLUTION

14.12.2026 · [Решение №003](https://github.com/hotjuice1/CINEBARMIX/blob/7afe840552b73c09a0d647289bdbaca5b3144e2c/docs/team/COORDINATOR.md) · OWNER_APPROVAL APPROVED · feature/playback. P0 не принят, P1 закрыт. PR №1 остаётся черновиком, без слияния в develop.

## Переход на №003

HEAD 28f1b6c019a7a57761a968cc5be3e7592541ca35 совпал с решением. [Push](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49351061091) и [PR](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49351082670) на a9c01d0977fed26e47b53c30d0b0767673fb7218 завершены. verify и TV прошли, security FAIL (63 совпадения, 17 версий, применимость не установлена). JVM 38 успешных, 1 пропущен. Строгий Gradle, Lint и Gitleaks прошли. [APK PR](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49351082670/artifacts/16791241560) SHA-256 c9b7352933bfabc934cf1ec2a98c44a234b4a622998b7bc100a9c88bac7afaad.

Эмулятор PR UHD AVC 3840 × 2160. Запуск 3363 мс (>3000), TTFF 2571 мс. За 33063 мс позиция +16104, rendered +162, dropped +253, 4,90 FPS, отношение 0,487. Управление и обновление 1 → 2 в одном запуске прошли, позиция 19644 мс. Переключения не было. Окно smoke 32 с, watchdog 20 с. Не подтверждены плавность, физический TCL, постоянный ключ, фактическое восстановление. Далее графы OSV, контролируемый отказ, подпись, PR и TCL.

## Историческая база 0ca06a8beff078534ab04da37416402ff007e4cf

[CI и APK](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49329797947/artifacts/16775273946) SHA-256 `bd2a104936814539777b55f95ad5405ae1df0aef751d90ee69b2ffeced1af899`. Smoke истекает 17.12.2026. JVM, Lint, APK и TV прошли. Старт 4293 мс, UHD AVC avc1.640033, 4 → 14 → 4 с. Паузы 4164/8328 мс, rendered 37/63, dropped 35/59, между ними перемотка. Плавность не подтверждена.

## Ограничения

Рейтинги заморожены. Wikidata остаётся резервом, срезы могут устареть, покрытие неполное. 26 детерминированных тестов зелёные. Сетевая проверка приложения пропущена из-за пустого результата, отдельная проверка API подтвердила присутствие утверждений. Не считать это подтверждением работы рейтингов на устройстве.
