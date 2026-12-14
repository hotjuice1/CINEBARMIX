# AUD-003 и AUD-009 · база 28f1b6c

[Первичный OSV](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49351082670/job/151872240706) и [сопоставление на c5731c8](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49362278318/job/151914481474) дали одинаковые 63 пары «версия модуля + GHSA». Все 17 версий выбраны Gradle. Из 383 записей 81 встретилась только в метаданных. Среди них совпадений нет. В 113 модулях debugRuntimeClasspath совпадений нет. Области пересекаются. Это проверка Maven-версий, не доказательство эксплуатации или безопасности приложения.

| Модуль и версия | Область | Число | Условие применимости для разбора |
|---|---|---:|---|
| com.google.guava:guava:31.1-jre | build/test | 3 | Room kapt и kaptTest, обработка входов компилятора |
| com.google.guava:guava:32.0.1-jre | build/plugin | 1 | Lint и AGP через gRPC |
| com.google.protobuf:protobuf-java:3.22.3 | build/plugin | 1 | Чтение protobuf в SDK и плагине |
| commons-io:commons-io:2.13.0 | build/plugin | 1 | Входы Lint и AGP |
| io.netty:netty-codec:4.1.93.Final | plugin | 3 | AGP через grpc-netty, проверить сетевой путь сборки |
| io.netty:netty-codec-http:4.1.93.Final | plugin | 19 | AGP через grpc-netty, проверить сетевой путь сборки |
| io.netty:netty-codec-http2:4.1.93.Final | plugin | 9 | AGP через grpc-netty, проверить сетевой путь сборки |
| io.netty:netty-common:4.1.93.Final | plugin | 2 | AGP через grpc-netty, проверить сетевой путь сборки |
| io.netty:netty-handler:4.1.93.Final | plugin | 7 | AGP через grpc-netty, проверить сетевой путь сборки |
| io.netty:netty-handler-proxy:4.1.93.Final | plugin | 1 | AGP через grpc-netty, проверить сетевой путь сборки |
| org.apache.commons:commons-compress:1.21 | build/plugin | 2 | Разбор архивов SDK |
| org.apache.httpcomponents:httpclient:4.5.6 | build | 1 | HTTP-клиент Lint через sdklib |
| org.bitbucket.b_c:jose4j:0.7.0 | plugin | 4 | Проверка токенов в bundletool |
| org.bouncycastle:bcpkix-jdk15on:1.67 | build/plugin | 2 | Разбор ключей и сертификатов SDK |
| org.bouncycastle:bcprov-jdk15on:1.67 | build/plugin | 5 | Криптография SDK и AGP |
| org.jdom:jdom2:2.0.6 | plugin | 1 | XML в Jetifier |
| org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24 | plugin | 1 | Кеш задач Kotlin |

Выполнение уязвимых операций из этих путей не установлено. Нет оснований исключать их автоматически. [GHSA-r937-wjx7-w2jp](https://github.com/advisories/GHSA-r937-wjx7-w2jp) требует отдельного решения по совместимости Kotlin и Compose. Отключение восстановления кеша ограничивает риск, версию плагина не исправляет.

## Проверка охвата

gradle/scopes.init.gradle записывает реальные рёбра при разрешении конфигураций обычной сборки, unit-тестов, kapt, Lint и инструментов. Артефакт dependency-graphs содержит graphs.jsonl и независимый список runtime. В osv-scope/scope.tsv есть кратчайший путь для каждой области и идентификаторы OSV. Историческая запись без выбранного пути получает metadata-only и остаётся блокирующей при совпадении. Отсутствие конфигураций, несовпадение runtime или незавершённое разрешение не позволяют получить PASS. Проверка не охватывает сборки, которые CI не выполнял, например release.

## Исходные пути и идентификаторы

- **com.google.guava:guava:31.1-jre** — GHSA-5mg8-w23w-74h3, GHSA-7g45-4rm6-3mm3, GHSA-xxph-c9ww-hj94
  :app:kapt → androidx.room:room-compiler:2.6.1 → com.google.auto:auto-common:0.11 → com.google.guava:guava:31.1-jre / :app:kaptTest → androidx.room:room-compiler:2.6.1 → com.google.auto:auto-common:0.11 → com.google.guava:guava:31.1-jre
- **com.google.guava:guava:32.0.1-jre** — GHSA-xxph-c9ww-hj94
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools:common:31.3.2 → com.google.guava:guava:32.0.1-jre / :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-core:1.57.0 → com.google.guava:guava:32.0.1-jre
- **com.google.protobuf:protobuf-java:3.22.3** — GHSA-735f-pc8j-v9w8
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools.lint:lint:31.3.2 → com.android.tools:sdk-common:31.3.2 → com.google.protobuf:protobuf-java:3.22.3 / :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → com.google.protobuf:protobuf-java:3.22.3
- **commons-io:commons-io:2.13.0** — GHSA-78wr-2p64-hpwj
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools.lint:lint:31.3.2 → com.android.tools.lint:lint-api:31.3.2 → commons-io:commons-io:2.13.0 / :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → commons-io:commons-io:2.13.0
- **io.netty:netty-codec:4.1.93.Final** — GHSA-3p8m-j85q-pgmj, GHSA-558v-64gr-wgg4, GHSA-mj4r-2hfc-f8p6
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-netty:1.57.0 → io.netty:netty-codec-http2:4.1.93.Final → io.netty:netty-codec:4.1.93.Final
- **io.netty:netty-codec-http:4.1.93.Final** — GHSA-38f8-5428-x5cv, GHSA-4mp9-239f-g9hg, GHSA-57rv-r2g8-2cj3, GHSA-5jpm-x58v-624v, GHSA-6cqp-g7gg-8hr5, GHSA-6jqx-86gh-f27w, GHSA-84h7-rjj3-6jx4, GHSA-8c42-7qj2-3j46, GHSA-f6hv-jmp6-3vwv, GHSA-fghv-69vj-qj49, GHSA-gcjf-9mgh-3p7g, GHSA-hvcg-qmg6-jm4c, GHSA-jppx-w49h-x2qq, GHSA-m4cv-j2px-7723, GHSA-mvh2-crg5-v77c, GHSA-pwqr-wmgm-9rr8, GHSA-q4f6-jm68-57ww, GHSA-v8h7-rr48-vmmv, GHSA-xxqh-mfjm-7mv9
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-netty:1.57.0 → io.netty:netty-codec-http2:4.1.93.Final → io.netty:netty-codec-http:4.1.93.Final
- **io.netty:netty-codec-http2:4.1.93.Final** — GHSA-563q-j3cm-6jxm, GHSA-5x3r-wrvg-rp6q, GHSA-93wv-jw9v-4972, GHSA-c2gf-v879-257j, GHSA-c69g-56f8-xwqj, GHSA-f6hv-jmp6-3vwv, GHSA-prj3-ccx8-p6x4, GHSA-w9fj-cfpg-grvv, GHSA-xpw8-rcwv-8f8p
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-netty:1.57.0 → io.netty:netty-codec-http2:4.1.93.Final
- **io.netty:netty-common:4.1.93.Final** — GHSA-389x-839f-4rhx, GHSA-xq3w-v528-46rv
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-netty:1.57.0 → io.netty:netty-codec-http2:4.1.93.Final → io.netty:netty-common:4.1.93.Final
- **io.netty:netty-handler:4.1.93.Final** — GHSA-3qp7-7mw8-wx86, GHSA-4g8c-wm8x-jfhw, GHSA-6mjq-h674-j845, GHSA-c4c3-7fpv-j4q5, GHSA-c653-97m9-rcg9, GHSA-fccg-mwvh-qqg4, GHSA-x4gw-5cx5-pgmh
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-netty:1.57.0 → io.netty:netty-codec-http2:4.1.93.Final → io.netty:netty-handler:4.1.93.Final
- **io.netty:netty-handler-proxy:4.1.93.Final** — GHSA-45q3-82m4-75jr
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → io.grpc:grpc-netty:1.57.0 → io.netty:netty-handler-proxy:4.1.93.Final
- **org.apache.commons:commons-compress:1.21** — GHSA-4265-ccf5-phj5, GHSA-4g9r-vxhx-9pgx
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools.lint:lint:31.3.2 → com.android.tools:sdklib:31.3.2 → org.apache.commons:commons-compress:1.21 / :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → com.android.tools:sdklib:31.3.2 → org.apache.commons:commons-compress:1.21
- **org.apache.httpcomponents:httpclient:4.5.6** — GHSA-7r82-7xv7-xcpj
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools.lint:lint:31.3.2 → com.android.tools:sdklib:31.3.2 → org.apache.httpcomponents:httpmime:4.5.6 → org.apache.httpcomponents:httpclient:4.5.6
- **org.bitbucket.b_c:jose4j:0.7.0** — GHSA-3677-xxcr-wjqv, GHSA-6qvw-249j-h44c, GHSA-7g24-qg88-p43q, GHSA-jgvc-jfgh-rjvv
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → com.android.tools.build:bundletool:1.15.6 → org.bitbucket.b_c:jose4j:0.7.0
- **org.bouncycastle:bcpkix-jdk15on:1.67** — GHSA-4cx2-fc23-5wg6, GHSA-wg6q-6289-32hp
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools.lint:lint:31.3.2 → com.android.tools:sdk-common:31.3.2 → org.bouncycastle:bcpkix-jdk15on:1.67 / :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → org.bouncycastle:bcpkix-jdk15on:1.67
- **org.bouncycastle:bcprov-jdk15on:1.67** — GHSA-4h8f-2wvx-gg5w, GHSA-8xfc-gm6g-vgpv, GHSA-hr8g-6v94-x4m9, GHSA-v435-xc8x-wvr9, GHSA-wjxj-5m7g-mg7q
  :app:detachedConfiguration1 → com.android.tools.lint:lint-gradle:31.3.2 → com.android.tools.lint:lint:31.3.2 → com.android.tools:sdk-common:31.3.2 → org.bouncycastle:bcprov-jdk15on:1.67 / :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → com.android.tools:sdk-common:31.3.2 → org.bouncycastle:bcprov-jdk15on:1.67
- **org.jdom:jdom2:2.0.6** — GHSA-2363-cqg2-863c
  :app:classpath → com.android.application:com.android.application.gradle.plugin:8.3.2 → com.android.tools.build:gradle:8.3.2 → com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10 → org.jdom:jdom2:2.0.6
- **org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24** — GHSA-r937-wjx7-w2jp
  :app:classpath → org.jetbrains.kotlin.kapt:org.jetbrains.kotlin.kapt.gradle.plugin:1.9.24 → org.jetbrains.kotlin:kotlin-gradle-plugin:1.9.24

## DEC-003-R01 · проверка обновлений

На [b08bc09](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49388744682) в строгом CI осталось девять совпадений, включая новое в Commons Lang. Изолированная [проверка версий](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49388731820) разрешила Lang 3.18.0 и Bouncy Castle jdk18on 1.85 вместо 1.67 только у четырёх потребителей Android SDK и AGP. Восемь совпадений перешли в metadata-only, единственный оставшийся выбранный модуль с совпадением — Kotlin Gradle Plugin 1.9.24. Из эталона удалены разрешения для старых артефактов Lang и BC. При повторном запросе Gradle должен отклонить их. Сканирование не содержит исключений. Полные пути и идентификаторы сохраняются в scope.tsv на 30 дней.

[GHSA-r937-wjx7-w2jp](https://github.com/advisories/GHSA-r937-wjx7-w2jp) затрагивает метаданные кеша сборки Kotlin. В CI отключены восстановление кеша setup-gradle и Gradle build cache. Это снижает риск, но не исключает все пути обработки метаданных. Для исправленной ветки Kotlin 2.4 требуется [пересмотр совместимости Android Gradle Plugin, D8 и R8](https://developer.android.com/build/kotlin-support) и замена текущей настройки Compose Compiler 1.5.14. Не исключать GHSA и не менять весь стек автоматически. Нужен отдельный согласованный объём миграции либо решение владельца и координатора об остаточном риске.
