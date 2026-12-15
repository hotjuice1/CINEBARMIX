# P0 SECURITY CLOSURE & FINAL ACCEPTANCE · DEC-004-R01

[Решение №004](https://github.com/hotjuice1/CINEBARMIX/blob/team/knowledge/docs/team/COORDINATOR.md) · OWNER_APPROVAL APPROVED · 15.12.2026 МСК. DEC-003-R01 замещено без завершения. [Draft PR №1](https://github.com/hotjuice1/CINEBARMIX/pull/1) feature/playback → develop. Не сливать. P0 не принят, P1 заблокирован.

## Контрольная точка до миграции

HEAD b5078245809544234f5ef5440eec5e8a0f6d5a0c, merge b885ece45b0475f4fa34ee6810d506808d99a72d. [CI](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49394953872) verify и tv PASS, security FAIL. Строгий Gradle, Lint, сборка, 43 JVM PASS и один пропуск. OSV 63 → 1, 401 координата, 104 только в метаданных, runtime 113 без совпадений, ошибок охвата 0. GHSA-r937-wjx7-w2jp в Kotlin Gradle Plugin 1.9.24. Исключений нет. Риск не принят.

[APK 1056](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49394953872/artifacts/16810686682) SHA-256 по CI c00e0e0d698fec86c5f7c3bf13b41258d5978deec32bca7d63c24e49322ac322. Только для диагностики. Внутри одного CI 1056 → 1057 сохранило закладку 18132 мс. Разные сборки подписываются разными debug-ключами. Нужна [подпись владельца](docs/BUILD.md) и проверка данных.

Эмулятор 3840 × 2160, старт 4671 мс при цели ≤3000, TTFF 3358 мс. За 33417 мс позиция +12570, показано 77 кадров, пропущено 258, 2,30 FPS. Плавность не подтверждена. Пульт, фокус и три контролируемых отказа прошли. [Переход UHD → Full HD](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49391544373/job/152021924885) на 8393 мс в обычном APK.

## Изолированная проверка

Ветка spike/dec-004. [Предварительная проверка](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49480896453) семи координат прошла. Gradle 9.3.1 исключён по [причинам безопасности](docs/BUILD.md). Wrapper 9.9.4 проверен в одноразовой среде. Build Tools 36.0.0 содержат aapt и apksigner.jar на Linux. Подпись на Windows не проверена.

Обе попытки на KGP/Compose 2.4.21, AGP/legacy-kapt 9.1.1 и Room 2.6.1 остановлены на `:app:kaptDebugKotlin`. Метаданные 2.4.0 при максимуме 2.0.0. [Вариант 1, 9d1d7a4](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49481148278/job/152324691028) — стандартный язык. [Вариант 2, 8ed29c6](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49481909812/job/152327217881) — languageVersion 2.0 принят с предупреждением об устаревании, ошибка прежняя. В debug kapt единственный прямой процессор — room-compiler 2.6.1. Схема ratings.db v1, minSdk 26 и applicationId сохранены в исходниках. Совместимость данных не испытана.

[Диагностический OSV](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49482664412) по [графам](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49481909812/artifacts/16851509746) — 508 координат, 104 только в метаданных, coverageErrors пуст. 89 уникальных пар модуль/версия и advisory. Все видны в дополнительных конфигурациях Unified Test Platform, одна также в plugin (Guava 33.3.1-jre, GHSA-xxph-c9ww-hj94). Runtime 113 без совпадений. Исходная GHSA Kotlin не обнаружена. Режим сбора метаданных расширяет граф. Сравнивать с обычным CI напрямую нельзя. Строгий CI, тесты, Lint, Gitleaks и APK на новом стеке не подтверждены. Миграция в feature/playback не перенесена.

[Сверка контрольных сумм](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49482801748) остановлена при перенаправлении kotlin-compiler-embeddable 2.4.0 из kotlinAbiValidationCompatClasspath на release-assets.githubusercontent.com. Это не доказательство подмены. 413 прежних хешей совпали, для 466 новых записей полная проверка не завершена. Рабочий компилятор в kotlinCompilerClasspath — 2.4.21. Эталон не изменён. Проверочные конфигурации оставлены в истории spike. В контрольной точке восстановлены прежние настройки и убран временный workflow.

Два варианта исчерпаны. До следующей попытки согласовать с координатором точечную проверку [Room 2.8.4](https://developer.android.com/jetpack/androidx/releases/room#2.8.4) с legacy-kapt на совместимость с метаданными 2.4. Сохранить схему и проверить чтение существующей БД. Совместимость пока неизвестна. Пересмотреть Guava и пути UTP по фактическим конфигурациям без исключений. Не переходить автоматически на KSP.

## Ограничения

Рейтинги заморожены. Wikidata остаётся резервом, срезы могут устареть, покрытие неполное. 26 детерминированных тестов зелёные. Сетевая проверка приложения пропущена из-за пустого результата, отдельная проверка API подтвердила присутствие утверждений. Не считать это подтверждением работы рейтингов на устройстве.
