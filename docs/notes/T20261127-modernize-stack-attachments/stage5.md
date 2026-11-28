# 段階 ⑤ Spring Boot 4.1.3 証跡

実行環境: OpenJDK 25（Homebrew `openjdk@25`）/ Spring Boot 4.1.3 / Maven Wrapper。MariaDB の Docker 検証（手順 M、往復検証）は別途行うため、この証跡の対象外。

## 管理版（`help:effective-pom`、Boot 4.1.3 + Spring Cloud 2025.1.5）

| 項目 | 版 |
|---|---|
| Spring Framework | 7.0.11 |
| Spring Security | 7.1.3 |
| Flyway | 12.4.0 |
| mysql-connector-j | 26.10.0 |
| H2 | 2.4.240 |
| Jackson 3（`jackson-bom`） / Jackson 2 BOM | 3.1.8 / 2.21.8 |
| Thymeleaf / thymeleaf-layout-dialect | 3.1.7.RELEASE / 4.0.1 |
| httpclient5 | 5.6.5 |
| JUnit Jupiter / Mockito / Byte Buddy | 6.0.3 / 5.23.0 / 1.18.17 |
| Lombok | 1.18.48 |
| HikariCP / Tomcat | 7.0.2 / 11.0.27 |
| Micrometer / Micrometer Tracing | 1.17.3 / 1.7.3 |
| spring-retry（Spring Cloud BOM 管理） | 2.0.13 |
| resilience4j-all（Spring Cloud BOM 管理） | 2.3.0 |

## 経過

- 公式文書: Spring Boot 4.0 Migration Guide と 4.1 Release Notes を確認。starter の改名（`web` → `webmvc`、`aop` → `aspectj`）、`spring-boot-starter-flyway` の新設、`-test` starter、`spring-boot-resttestclient` モジュール、`TestRestTemplate` の移動先 `org.springframework.boot.resttestclient`、Jackson 3 の `tools.jackson` を確認。
- `pom.xml`: parent 4.1.3、Spring Cloud 2025.1.5、doma-spring-boot-starter 3.0.0、starter の付け替え、tracing 依存（`micrometer-tracing-bridge-otel`、`opentelemetry-exporter-zipkin`）の削除、テスト依存の整理。
- コンパイル: starter 付け替え後、パッケージ移動（UserDetailsServiceAutoConfiguration は org.springframework.boot.security.autoconfigure、CacheProperties は org.springframework.boot.cache.autoconfigure、FlywayMigrationStrategy は org.springframework.boot.flyway.autoconfigure、PathPatternRequestMatcher は org.springframework.security.web.servlet.util.matcher、AutoConfigureMockMvc は org.springframework.boot.webmvc.test.autoconfigure、TestRestTemplate は org.springframework.boot.resttestclient。いずれも 4.1.3 の jar で実在を確認）と Jackson 3（tools.jackson.databind.ObjectMapper / tools.jackson.core.JacksonException）を反映して main・test がコンパイルできた。
- 全テスト（Spring Cloud 2025.1.5 構成）: 1067 件中 2 件が `DevSecurityConfigTest` の `NoClassDefFoundError`（`ClientHttpRequestFactoryBuilder`。`TestRestTemplate` が `spring-boot-http-client` を要する）。`spring-boot-starter-restclient` を test スコープで追加して解消（`DevSecurityConfigTest`、`SecurityConfigIntegrationTest` 計 14 件成功）。
- 一時的に `spring-boot-properties-migrator`（4.1.3）を runtime に入れて dev 起動した。移行・無視された設定の報告は出なかった（WARN は H2 2.4.240 が Flyway の検証済み版より新しい旨のみ）。
- dev 起動で次を発見した。
  1. Spring Cloud 2025.1.5 の `spring-cloud-starter-circuitbreaker-resilience4j` は `resilience4j-spring-boot3` 2.3.0 と Jackson 2（`jackson-databind` 2.21.8）を推移依存で引く。Registry の Bean は生成されるが、`registerHealthIndicator: true` に対する `circuitBreakers` / `rateLimiters` のヘルス構成要素が `/actuator/health` に出ない（Boot 4 でヘルスのパッケージが移動したため）。
  2. 推移依存の Jackson 2 が classpath にあると、Thymeleaf 3.1.7 の JavaScript シリアライザ（`StandardJavaScriptSerializer`）が Jackson 2 を優先して選び、`jackson-datatype-jsr310` が無いため `/v3/corporate` の `LocalDate` の直列化が `InvalidDefinitionException` で失敗した（HTTP は 200 のまま本文が途中で切れる）。Jackson 2 が無ければ Thymeleaf は Jackson 3 を使う（`findAndAddModules`、`WRITE_DATES_AS_TIMESTAMPS` 無効）。
  - 対処: 設計書の代替案（Spring Cloud の BOM とスターターを外し、`resilience4j-spring-boot4` 2.4.0 と `resilience4j-all` 2.4.0 へ直接寄せる）を採った。`spring-retry` は Boot が管理しないため `spring-retry.version` 2.0.13 を明示。
- 直接寄せた構成で dev 起動し直した。Flyway 33 本を適用（v1.0.4）、`/actuator/health` が UP で `circuitBreakers` / `rateLimiters` の構成要素（`yml` の `failureRateThreshold: 100` など）が出る。`/v3/corporate?code=9001` の `LocalDate` は `["2024-03-31","2025-03-31"]` の ISO 文字列で直列化される。Spring Cloud 由来の `discoveryComposite` / `refreshScope` は無くなった。
- prod プロファイルでも一時的に migrator 付きで起動を試みた（H2 に向けた。起動自体は DB 初期化で失敗するが、設定の読み込み段階の報告は出る）。無視・改名の報告は無し。`application-prod.yml` の `management.endpoint.env.access: none` は 3.4 以降の名前のまま。
- 使用が無いことを確認: `@RestController` / `@ResponseBody` / `ResponseEntity` は main に 0 件。Jackson を通る箇所は、(1) EDINET 応答の読み取り（`RestClient` の既定コンバータ。応答クラスは `@JsonIgnoreProperties(ignoreUnknown = true)` を明示）、(2) `AnalysisPresenter` / `IndexPresenter` の `ObjectMapper#writeValueAsString`（`List` / `Map` / `BigDecimal` / `LocalDate` のみ）、(3) Thymeleaf のインライン JavaScript、の 3 つ。

## 結果の要約

| 条件 | 結果 |
|---|---|
| C1 | `./mvnw -B clean test -DexcludedGroups=playwright` 全件成功（1067 件、失敗 0、エラー 0、スキップ 0） |
| C2 | `./mvnw -B clean package -DskipTests` BUILD SUCCESS（`target/fundanalyzer-2.5.23-SNAPSHOT.jar`） |
| C3 | PMD 2111（基準 2111）、CPD 47（48）、SpotBugs 170（170）、Checkstyle 4592（4593。`checkstyle:check` は従来どおり違反ありで終了コード 1）。`test-compile pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs` は BUILD SUCCESS |
| C4 | dev 起動（`spring-boot:run`）で Flyway 33 本を適用（v1.0.4）、`/actuator/health` が UP、`/v3/index`・`/v3/corporate?code=9001`・`/v3/edinet-list`・`/v3/edinet-list-detail?submitDate=2026-03-25`・`/v3/analysis`・チャート 3 種が 200。`Using generated security password` は出ない。新顔の WARN・ERROR は無し（H2 2.4.240 の Flyway 警告のみ）。プロセスは停止済み |
| セキュリティ | 応答ヘッダ（CSP、`X-Frame-Options: DENY`、`X-Content-Type-Options`、`Referrer-Policy`）は `SecurityConfigIntegrationTest` の断言どおり。`SecurityConfigIntegrationTest`・`DevSecurityConfigTest` は断言を変えずに通る。dev の `/actuator/env`・`/actuator/configprops` は 404、dev の exposure は `health,info`、prod の exposure は `health,info,prometheus,circuitbreakers,ratelimiters`（env・configprops 無し。`management.endpoint.env.access: none`） |
| 段階 ④ の特性化 | `EdinetRedirectNotFollowedTest`、`RestClientTimeoutTest`、`EdinetFailureCharacterizationTest`、`JsoupFailureCharacterizationTest`、`EdinetReadTimeoutSemanticsTest` は断言を変えずに全件成功 |

C3 の CPD は 1 件減、Checkstyle は 1 件減（Jackson の import 整理と `throws` 句の削除による）。

## 変更

| ファイル | 変更 | 理由 |
|---|---|---|
| `pom.xml` | parent 4.1.3、`spring-boot-starter-web` → `-webmvc`、`-aop` → `-aspectj`、`flyway-core` → `spring-boot-starter-flyway`（`flyway-mysql` は残す）、`doma-spring-boot-starter` 3.0.0、`spring-boot-h2console`（runtime）を追加、tracing 依存 2 件を削除、Spring Cloud の BOM とスターターを外して `resilience4j-spring-boot4` / `resilience4j-all` 2.4.0 へ、`spring-retry` 2.0.13 を明示、テスト依存を `-test` starter へ（`spring-boot-starter-test`、`-webmvc-test`、`-security-test`、`spring-boot-resttestclient`、`spring-boot-starter-restclient`）、junit-vintage の除外を削除 | 公式文書と `effective-pom`、`dependency:tree` で確認 |
| `FundanalyzerApplication`、`CacheConfig`、`FlywayConfig` | import 先を移動後のパッケージへ | 4.1.3 の jar で実在を確認 |
| `DevSecurityConfig` | `AntPathRequestMatcher` → `PathPatternRequestMatcher.withDefaults().matcher(...)` | Security 7 で削除 |
| `AnalysisPresenter`、`IndexPresenter` と各テスト | `tools.jackson.databind.ObjectMapper`、`tools.jackson.core.JacksonException`（非検査）。`throws JsonProcessingException` を削除し、`catch` は `JacksonException` へ | Jackson 3。catch の位置は変えていないため、失敗時の分岐は同じ |
| `DevSecurityConfigTest`、`SecurityConfigIntegrationTest`、`IndexSystemEventRenderingTest` | `TestRestTemplate`、`@AutoConfigureMockMvc` の import のみ | パッケージ移動。断言は変更なし |

## 設計と違う点・判断

- Spring Cloud 2025.1.5 を使わず `resilience4j-spring-boot4` 2.4.0 へ直接寄せた（設計書の代替案）。理由は上記の 2 点（ヘルス構成要素の欠落、推移依存の Jackson 2 による Thymeleaf の直列化失敗）。コードが使うのは Registry と `application.yml` の `resilience4j.*` だけで、Spring Cloud の機能は使っていない。
- `spring-boot-h2console` を追加した。Boot 4 で H2 コンソールの自動構成が独立モジュールになり、どの starter にも含まれないため。dev の H2 コンソール（`/h2-console/`）は 200 で、`DevSecurityConfigTest` も通る。runtime スコープで、`spring.h2.console.enabled` は dev のみ true。
- `spring-boot-starter-restclient` を test スコープで追加した。`TestRestTemplate` が `ClientHttpRequestFactoryBuilder`（`spring-boot-http-client`）を要するため。本体は `RestClient.builder()` を直接使うので不要。
- tracing の 2 依存は削除した（`management.tracing.enabled: false` の無効運用で、`@Observed` は `micrometer-observation` で動く）。`application.yml` の `management.tracing.*`・`management.otlp.tracing.*` は対応する依存が無くなり、読まれない設定として残っている。

## Jackson 3 の既定値差

- 本体の Jackson 利用は 3 か所のみ（EDINET 応答の読み取り、2 つの Presenter の `writeValueAsString`、Thymeleaf のインライン JavaScript）。`@RestController` / `@ResponseBody` は無い。
- EDINET 応答クラスは `@JsonIgnoreProperties(ignoreUnknown = true)` を明示しており、未知プロパティの既定値差の影響を受けない。EDINET の試験（`EdinetClientTest` ほか）は成功。
- 日付: Thymeleaf の Jackson 3 経路は `WRITE_DATES_AS_TIMESTAMPS` を無効にし、`LocalDate` を ISO 文字列（`"2024-03-31"`）で出す。更新前（Jackson 2 + jsr310）の出力形式と同じ。
- Jackson 2 を classpath から外した（`com.fasterxml.jackson.core:jackson-annotations` のみ残る。アノテーションは Jackson 3 も同じパッケージを使う）。残すと Thymeleaf が Jackson 2 を優先して `LocalDate` の直列化に失敗する。

## 残り

- MariaDB 10.7.3 の Docker 検証（手順 M、往復検証）は別担当。
- 更新前の dev 起動での HTML の突き合わせは行っていない（git stash をしない方針のため、テストの断言と上記の出力確認で代えた）。

## MariaDB 10.7.3 互換検証（本検証）

使い捨ての `mariadb:10.7.3`（Docker、`@@version` は `10.7.3-MariaDB-1:10.7.3+maria~focal`）に対し、dev プロファイルの実起動で検証した。資格情報は使い捨ての値を環境変数（`SPRING_DATASOURCE_PASSWORD` / `SPRING_FLYWAY_PASSWORD`）で渡し、ファイルには残していない。起動ログ: [stage5-mariadb-new.log](stage5-mariadb-new.log)（パスワード・API キーに該当する文字列が無いことを grep で確認済み）。

### 起動方式

- dev プロファイルのまま、起動引数で次を上書きした。prod プロファイルは使っていないため、スケジューラは起動しない。外部サイトへ出る操作は行っていない。
  - `--spring.datasource.url` / `--spring.flyway.url`（`jdbc:mysql://localhost:3306/fundanalyzer?serverTimezone=Asia/Tokyo…`。パラメータは `application-prod.yml` に合わせた）
  - `--spring.datasource.username` / `--spring.flyway.user`（`root`）、`--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver`、`--doma.dialect=mysql`
  - `--spring.sql.init.mode=never`、`--spring.h2.console.enabled=false`
  - prod と同じ Flyway 設定: `--spring.flyway.schemas=fundanalyzer`、`baseline-on-migrate=true`、`baseline-version=0.1.0`、`baseline-description=Initial`、`locations=classpath:db/migration`
- DB の初期状態: V0.1.0 相当のスキーマ（`V0.1.0__init_create.sql` の `company.industry_id` の `INT(10)` だけを `BIGINT UNSIGNED` に置き換えたもの。リポジトリのファイルは変更していない）を `utf8mb4` で流した空のデータベース。空の DB に V0.1.0 をそのまま流すと外部キーの型不一致（Error Code 1005）で失敗する点は、更新前から同じ。
- 画面確認用のデータ: Flyway の locations に `db/dataset` を含めない（prod と同じ）ため、`src/main/resources/db/dataset/V1.0.0〜V1.0.4` を起動後に `mariadb` クライアントで（`--default-character-set=utf8mb4`）直接投入した。Flyway の履歴表には載らない。
- 実施上の注意: 最初の投入で、クライアントの文字セット指定を忘れて業種名などが文字化けし、`/v3/corporate` ほか 4 画面が 500（`業種IDが存在しません。`）になった。DB を作り直し、`utf8mb4` を指定して投入し直した後の結果を以下に記す。アプリの不具合ではなく、検証手順の問題。

### 使用された版

| 項目 | 版 |
|---|---|
| Spring Boot | 4.1.3 |
| Flyway（flyway-core / flyway-mysql） | 12.4.0 |
| mysql-connector-j | 26.10.0 |
| JDK | 25（`openjdk@25`） |

版はビルドした jar の `BOOT-INF/lib` で確定した。

### Flyway の結果

| 項目 | 結果 |
|---|---|
| 検出された DB | `Database: jdbc:mysql://localhost:3306/fundanalyzer?serverTimezone=Asia/Tokyo (MySQL 5.5)`。MariaDB とは判定されず MySQL 5.5 と表示される（Connector/J が MariaDB のサーバ版 `5.5.5-10.7.3-MariaDB` を `5.5.5` と読むため。更新前の検証と同じ） |
| 検証 | `Successfully validated 28 migrations`。履歴表が無い状態で V0.1.0 を baseline とした（`Successfully baselined schema with version: 0.1.0`） |
| 適用 | V0.1.1〜V0.4.8 の 27 本を 0.841 秒で適用（`now at version v0.4.8`）。`flyway_schema_history` は 28 行（baseline 1 行 ＋ 27 行） |
| 警告 | 未サポート版・版の不一致を示す Flyway の警告は無し |

### 起動と health

| 項目 | 結果 |
|---|---|
| `Started FundanalyzerApplication` | 10.001 秒 |
| `http://localhost:8989/actuator/health` | `UP`（db: UP、`database: MySQL`） |
| `Using generated security password` | 出ない |

### 画面の HTTP ステータス（seed 投入済みの DB）

| URL（`/fundanalyzer` 配下） | ステータス |
|---|---|
| `/v3/index`、`/v3/index?target=all`、`/v3/index/table`、`/v3/index/9001/summary` | 200 |
| `/v3/corporate?code=9001` | 200 |
| `/v3/edinet-list`、`/v3/edinet-list/table` | 200 |
| `/v3/edinet-list-detail?submitDate=2026-03-27` | 200 |
| `/v3/analysis`、`/v3/analysis/9001/chart`、`/v3/analysis/backtest`、`/v3/analysis/distribution` | 200 |
| `/v3/dashboard` | 200 |
| `/v3/valuation` | 302（`/v3/analysis` へのリダイレクト） |

### 外部へ出ない操作

seed 投入後の件数: company 16、corporate_view 12、edinet_list_view 4、analysis_result 15、valuation 5、valuation_view 5、financial_statement 10、system_event 0。POST は `/v3/index` の meta タグ `_csrf` のトークンを `X-CSRF-TOKEN` ヘッダで付与した。

| 操作 | ステータス | 結果 |
|---|---|---|
| `GET /v1/update/corporate/view`（バッチ upsert、非同期） | 302 | `corporate_view` 12 行、更新時刻が更新された |
| `GET /v1/update/edinet/view`（バッチ upsert） | 302 | `edinet_list_view` 4 行、更新時刻が更新された |
| `GET /v1/admin/analysis/recalculate/preview` | 302 | エラー無し |
| `POST /v1/admin/analysis/recalculate`（入力無しの seed のまま） | 302 | target=15, updated=0, failed=15, valuationUpdated=5（`valuation_view` が 5 行から 10 行へ増えた） |
| `GET /v1/admin/valuation/catch-up/preview` | 302 | エラー無し |
| `POST /v3/index/favorite`、`/v3/index/star`、`/v3/corporate/favorite`、`/v3/corporate/star`（`code=9001`、company の更新） | 200 | 例外なし |
| `POST /v1/update/all-done/status`（実在の書類 ID `S0000005`） | 302 | `/v3/edinet-list-detail` へ遷移、エラー無し |
| `POST /v1/update/all-done/status`（存在しない書類 ID） | 500 | `FundanalyzerNotExistException`（業務例外。SQL エラーではない） |
| `GET /v3/index?page=1&size=5&sort=code,asc`、`GET /v3/index/table?q=…&target=all`、`GET /v3/edinet-list/table?page=1`（検索・ページング） | 200 | 例外なし |
| `POST /v1/fix-fundamental-value`（`S0000011` の貸借対照表・科目 5、値 1 億。前回値 90 億との乖離が閾値外） | 302 | `financial_statement` へ INSERT（`S0000011` の行が 1 行から 2 行になった）。**`system_event` へ INSERT**（`WARNING`、`FinancialStatementSpecification`、1 件）。`/v3/index` は 200 のまま |
| 同じ `POST /v1/fix-fundamental-value` をもう一度 | 302 | 一意制約違反（`UniqueConstraintException`）を捕捉してスキップ（DEBUG ログ「一意制約違反のため、データベースへの登録をスキップします」）。行は増えない |
| `POST /v1/admin/analysis/recalculate`（`S0000010` の貸借対照表 5 科目・損益計算書 2 科目を `mariadb` クライアントで `financial_statement` に追加してから） | 302 | target=15, **updated=1**, failed=14, valuationUpdated=5。`analysis_result` の ID 9 が 企業価値 6000 → 13600、RIM 理論株価 NULL → 3750 に **UPDATE** された |

- 前回確かめられなかった `system_event` の INSERT と `analysis_result` の UPDATE は、いずれも外部へ出ない方法（手動の財務諸表値の登録、テスト用データの追加後の再計算）で通った。
- 起動後ログ全体の確認: `DOMA[0-9]`、`SQLSyntaxErrorException`、`BadSqlGrammarException`、`DataAccessException`、`DataIntegrity` は 0 件。ERROR は存在しない書類 ID による 1 件のみ。WARN は seed 起因の業務上のもの（再計算スキップ、投資指標の突合対象外、ビュー更新対象外、`system_event` に記録した乖離警告）。

### 確かめていない範囲

- 外部サイトへ出る操作（`POST /v1/update/edinet-list`、`/v1/scrape/date`、`/v1/scrape/id`、`/v1/analyze/date`、`/v2/import/stock/date`、`/v2/evaluate`、valuation catch-up の実行）。外部サイトへの実リクエストが出るため。これらに紐づく INSERT のうち、`financial_statement` と `system_event` は上記の手動登録経由で通ったが、取り込み・株価・評価・分析結果の INSERT は MariaDB で未実行。
- prod プロファイルでの起動（prod の bind、スケジューラ、Hikari の prod 設定）。
- 画面のスクリーンショット。HTTP ステータスのみを記録した。
- `jdbc:mariadb://` と MariaDB 用ドライバ（Flyway が MariaDB と判定する構成）。

## 往復検証

旧スタックは、リリースタグ v2.5.22 の jar（Java 17 / Spring Boot 3.1.0）。同じ MariaDB 10.7.3（使い捨ての Docker）の同じデータベースを、旧 → 新 → 旧の順に使い回した。起動方式は上の「起動方式」と同じ（dev プロファイル、接続・Flyway・baseline の上書き）。旧 jar は JDK 17、新 jar は JDK 25 で起動した。起動ログ: [旧・1 回目](stage5-mariadb-old-before.log)、[旧・3 回目](stage5-mariadb-old-after.log)（パスワード・API キーに該当する文字列が無いことを grep で確認済み。新スタックの 2 回目の起動ログは保存していない）。

### 使用された版

| 項目 | 旧スタック（v2.5.22） | 新スタック |
|---|---|---|
| Spring Boot | 3.1.0 | 4.1.3 |
| Flyway（flyway-core / flyway-mysql） | 9.16.3 | 12.4.0 |
| mysql-connector-j | 8.0.33 | 26.10.0 |
| Doma（doma-core） | 2.53.2 | 3.15.0 |
| JDK | 17 | 25 |

### 手順と結果

| 段階 | 内容 | 結果 |
|---|---|---|
| 1. 旧 jar（空の DB） | V0.1.0 相当のスキーマ（上と同じ手で用意したもの）＋ baseline 設定で起動 | `Successfully validated 28 migrations`、`Successfully baselined schema with version: 0.1.0`、V0.1.1〜V0.4.8 の 27 本を 0.698 秒で適用（`now at version v0.4.8`）。Flyway の検出 DB は `MySQL 5.5`。`Started FundanalyzerApplication` 6.878 秒、health `UP`。`flyway_schema_history` は 28 行、最終版 0.4.8、全行 `success=1` |
| 2. 新 jar（旧 jar が作った DB） | 同じ DB に新 jar を起動し、書き込み操作を実施 | `Successfully validated 29 migrations`（履歴表の baseline 行を含む件数）、`Current version of schema: 0.4.8`、`Schema is up to date. No migration necessary.`。追加適用されたマイグレーションは無し。履歴表の行数・版・チェックサムは旧 jar 起動直後と完全に一致（28 行、検証エラー無し）。`Started FundanalyzerApplication` 5.657 秒、health `UP` |
| 3. 旧 jar（新 jar が書いた DB） | 同じ DB に旧 jar を再起動 | `Successfully validated 29 migrations`、`Current version of schema: 0.4.8`、`Schema is up to date. No migration necessary.`。**起動に成功**。`Started FundanalyzerApplication` 6.09 秒、health `UP`。履歴表は 28 行のまま、`success=0` の行は無し。起動後ログに DOMA エラーコード・SQL 例外・DataAccess 例外・ERROR は無し |

### 段階 1 の画面（空の DB）

`/v3/index`、`/v3/index?target=all`、`/v3/index/table`、`/v3/index/9001/summary`、`/v3/edinet-list`、`/v3/edinet-list/table`、`/v3/analysis`、`/v3/analysis/9001/chart`、`/v3/analysis/backtest`、`/v3/analysis/distribution`、`/v3/dashboard` は 200、`/v3/valuation` は 302。`/v3/corporate?code=9001` と `/v3/edinet-list-detail?submitDate=2026-03-27` は 500（`FundanalyzerNotExistException`。空の DB に会社・提出日が無いための業務例外で、SQL エラーではない）。

### 段階 2 の書き込み（新 jar）

画面確認用のデータ（`db/dataset` の 5 本）と `S0000010` の財務諸表 7 行を `mariadb` クライアントで投入した後、新 jar で次を実施した。

| 操作 | ステータス | 結果 |
|---|---|---|
| ビュー更新 2 本（`/v1/update/corporate/view`、`/v1/update/edinet/view`） | 302 | `corporate_view` 12 行、`edinet_list_view` 4 行 |
| 再計算 preview / `POST /v1/admin/analysis/recalculate` | 302 | 1 回目 updated=1, failed=14, valuationUpdated=5（`analysis_result` の ID 9 が 企業価値 6000 → 13600、RIM 理論株価 NULL → 3750）。2 回目は skipped=1（同じ値に収束） |
| favorite・star のトグル 4 本、`all-done/status`（実在 ID）、存在しない ID（500、業務例外） | 200 / 302 / 500 | 例外なし |
| `POST /v1/fix-fundamental-value`（乖離が閾値外の値）、同じものの再送 | 302 / 302 | `financial_statement` へ INSERT ＋ `system_event` へ INSERT（1 件）、再送は一意制約違反を捕捉してスキップ |
| 画面 | 200 | 段階 3 と同じ 14 URL が 200（`/v3/valuation` は 302）。`valuation_view` は 5 行から 10 行へ増えた |

書き込み後の件数: financial_statement 18、system_event 1、valuation_view 10。新ログに DOMA エラーコード・SQL 例外・DataAccess 例外は無し（ERROR は存在しない書類 ID による 1 件のみ）。

### 段階 3: 旧 jar が新 jar の書いたデータを読めること

- 14 画面すべてが 200（`/v3/valuation` は 302）。`/v3/corporate?code=9001` と `/v3/edinet-list-detail` も 200。
- `/v3/index` の直近システムイベントに、新 jar が記録した `system_event` の内容が表示された。新 jar が更新した `analysis_result`（ID 9、企業価値 13600）が `/v3/corporate` に表示された。
- 旧 jar でも、ビュー更新 2 本・再計算（updated=0, skipped=1, failed=14）・favorite/star トグル・`all-done/status`・検索・ページング・財務諸表値の登録（再送のため一意制約違反としてスキップ）を実行し、いずれも例外なく成功した。`analysis_result` の値と `system_event` の件数は変わらなかった。

### 結論と、この結果が成り立つ条件

- 旧 jar（v2.5.22）を、新 jar が起動・書き込みした DB でそのまま再起動できた。設定での回避は不要だった。Flyway の履歴表に旧 jar が解決できない行は無く、検証エラー（チェックサム不一致など）も出なかった。
- これは、v2.5.22 と本作業ツリーの間でマイグレーション（`src/main/resources/db/migration`）に追加・変更が無い（`git diff v2.5.22 HEAD` が空）ため。履歴表と DB スキーマは新旧で同一のまま、アプリと Flyway・ドライバの版だけが異なる。
- v2.5.22 以降にマイグレーションが追加された版を新 jar として起動すると、その後の旧 jar 再起動では、旧 jar が知らない適用済みマイグレーションが履歴表に残る。この場合の旧 jar の挙動（Flyway 9.16.3 の検証エラーになるか、`ignoreMigrationPatterns` などの設定で回避できるか）は、本検証の範囲外で確かめていない。
- 新 jar（Doma 3.15.0 / Connector/J 26.10.0）が書いたデータ（日時・数値・文字列）を、旧 jar（Doma 2.53.2 / Connector/J 8.0.33）が文字化け・変換エラーなく読めた。

### 確かめていない範囲

- prod プロファイルでの往復（スケジューラ、prod の Hikari 設定）。
- 外部サイトへ出る操作を伴う書き込み（取り込み、スクレイピング、株価、評価）の往復。
- 新旧の起動順の入れ替え（新 → 旧 → 新）、旧 jar で作った DB に新 jar が追加マイグレーションを適用するケース（追加マイグレーションが存在しないため）。
- 履歴表の `installed_on` / `execution_time` など、チェックサム以外の列の比較。
