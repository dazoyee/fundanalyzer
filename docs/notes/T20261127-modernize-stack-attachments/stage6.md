# 段階 ⑥ 仮想スレッド 証跡

実行環境: OpenJDK 25（Homebrew `openjdk@25`）/ Spring Boot 4.1.3 / Maven Wrapper。

## 結果の要約

| 条件 | 結果 |
|---|---|
| `@Async` が仮想スレッド | 通る（`AsyncSchedulingConfigTest`） |
| 同時実行数が上限以内 | 通る（上限 50 で 120 件投入時の最大 50、上限 3 で最大 3 かつ全件完了） |
| スケジューラの直列 | 通る（`spring.task.scheduling.simple.concurrency-limit: 1`。設定で保てた） |
| 同時リクエストでコネクション待ちなし | 通る（100・200 並列、成功率 100%、`Connection is not available` 0 件） |
| C1 | 1071 件成功（1067 + 4） |
| C2 | BUILD SUCCESS |
| C3 | PMD 2111 / CPD 47 / SpotBugs 170 / Checkstyle 4594（増分なし） |
| C4 | 上記のとおり |
| 止まる条件 | いずれにも当たらない |

設計との差:
- 自前の `SimpleAsyncTaskExecutor` Bean ではなく、Spring Boot の公式設定（`spring.threads.virtual.enabled`、`spring.task.execution.simple.concurrency-limit`、`spring.task.scheduling.simple.concurrency-limit`）で実現した（自前 Bean は不要）。上限の設定キーは `app.config.executor.*` ではなく Boot の `spring.task.execution.simple.concurrency-limit`。
- 置換前の `executor` Bean は `@Async` の既定になっておらず、`@Async` は上限なしの `SimpleAsyncTaskExecutor`（非仮想）で動いていた。上限 50 は置換前には効いていなかった制限を新たに課すもの（超過時は呼び出し側が待機）。
- `application-prod.yml` への `spring.threads.virtual.enabled` の追加は、共通の `application.yml` で足りるため行っていない。

## 経過

### 特性化テスト（置換前）

`AsyncSchedulingConfigTest`（`ApplicationContextRunner`。`application.yml` を読み、`AppConfig` を import し、`TaskExecutionAutoConfiguration` と `TaskSchedulingAutoConfiguration` を有効にする）で、置換前の実装を固定した。3 件が通る。

| 観点 | 置換前の実測 |
|---|---|
| `@Async` の実行スレッド | `SimpleAsyncTaskExecutor-1`、仮想スレッドではない |
| `executor` Bean（`ThreadPoolTaskExecutor`）は `@Async` の既定か | 既定ではない。`TaskExecutor` 型の Bean が `executor` と `taskScheduler`（`ThreadPoolTaskScheduler` も `TaskExecutor`）の 2 つあり、型での一意解決ができず、`taskExecutor` 名の Bean も無いため、Spring が既定の `SimpleAsyncTaskExecutor`（上限なし）へ落ちる |
| `@Async` の同時実行数 | 120 件を同時に投入して最大 120。上限なし（`core 50 / queue 50 / max 500` は効いていない） |
| スケジューラ | 同時刻に起動する 3 件の最大同時実行数 1、スレッドはすべて `scheduling-1`（直列） |

ログ: scratchpad の `s6-char-before.log`。

### 置換（設定で実現）

- `application.yml`: `spring.threads.virtual.enabled: true`、`spring.task.execution.simple.concurrency-limit: 50`、`spring.task.scheduling.simple.concurrency-limit: 1`。公式文書（Spring Boot の Task Execution and Scheduling）で、仮想スレッド有効時は `SimpleAsyncTaskExecutor` / `SimpleAsyncTaskScheduler` が自動構成されること、上記 2 つの上限キーが存在することを確認した。
- `AppConfig`: 自前の `executor` Bean と `@Async` の重複（`@EnableAsync`）を削除（`FundanalyzerApplication` に残す）。`app.config.executor.*` を `application.yml` と `application-prod.yml` から削除（`application-dev.yml` には元から無い）。自前 Bean が要らないため、設定のみで実現した。

### 置換後のテスト（`AsyncSchedulingConfigTest` 4 件、通る）

| 観点 | 置換後の実測 |
|---|---|
| `@Async` の実行スレッド | 仮想スレッド（`isVirtual()` が true）。`executor` Bean は無く、`applicationTaskExecutor`（`SimpleAsyncTaskExecutor`）が既定になる |
| 同時実行数 | yml の上限 50 で、120 件投入時の最大 50。上限 3 に下げて 10 件投入時の最大 3、待機した呼び出しも含め 10 件すべて完了 |
| スケジューラ | `SimpleAsyncTaskScheduler`。同時刻起動 3 件の最大同時実行数 1（直列）。`concurrency-limit: 1` で保てた |

ログ: `s6-char-after.log`。
- C1: 1071 件（1067 + 追加 4）全件成功。C2: package -DskipTests BUILD SUCCESS。
- C3: PMD 2111（基準 2111）、CPD 47（47）、SpotBugs 170（170）、Checkstyle 4594（ログの警告行数。`AppConfig` の警告は `executor` 削除で減り、他ファイルは未変更。増分なし）。
- `parallelStream`: `grep -rn parallelStream src/main` は 6 箇所・5 ファイル（変更しない）。
- C4（dev 起動。`-Dspring.datasource.hikari.maximum-pool-size=50 -Dspring.datasource.hikari.connection-timeout=15000 -Dspring.datasource.hikari.max-lifetime=180000` で prod と同じプール設定に揃えた。dev の既定の最大は 10）: Flyway 33 本適用（v1.0.4）、`/actuator/health` UP、`/v3/index` 200。`GET /v1/update/corporate/view` は 302 で返り、`@Async` の更新処理がログに「表示アップデートが正常に終了しました」（52〜164ms）を出して完了（実行スレッド名 `task-N`）。プロセスは停止済み。
- 同時リクエスト: `/v3/index`（DB 参照）へ 100 並列で 100/100 が 200（最大 0.94 秒）、200 並列で 200/200 が 200（最大 2.25 秒）。ログに `Connection is not available` は 0 件。負荷中の `jcmd Thread.dump_to_file` で、ルートのスレッドコンテナが 15 本から 62 本に増え、リクエスト処理が仮想スレッドで動くことを確認した。
- ピン留め: JFR・`-Djdk.tracePinnedThreads` は取っていない（JDK 24 以降は synchronized で固定されないため）。
