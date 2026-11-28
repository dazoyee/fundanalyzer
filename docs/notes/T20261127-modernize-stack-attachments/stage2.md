# 段階 ② Spring Boot 3.5.16 + Doma 3 証跡

実行環境: Java 17.0.19 / Maven Wrapper 経由の Maven 3.9.16

## 版の変更

| 対象 | 変更前 | 変更後 | 備考 |
|---|---|---|---|
| Spring Boot 親 | 3.1.0 | 3.5.16 | |
| Spring Cloud | 2022.0.3 | 2025.0.3 | Maven Central の 2025.0.x の最新 |
| doma-spring-boot-starter | 1.7.0 | 2.4.0 | Central で実在を確認 |
| doma-core / doma-processor | 2.53.2 | 3.15.0 | プロパティ `doma.version` で揃える。doma-processor は `annotationProcessorPaths` のみ（provided 依存を廃止）。doma-core は明示 |
| spring-retry | 2.0.1（独自指定） | Boot 管理版（2.0.13） | 独自指定を外した。Boot 3.5.16 の BOM が同版を管理するため |
| caffeine | 3.1.5（独自指定） | Boot 管理版（3.2.4） | 独自指定を外した。BOM が管理するため |
| thymeleaf-layout-dialect | 3.2.0（独自指定） | Boot 管理版（3.4.0） | 独自指定を外した。BOM が管理するため |
| 独自指定を残したもの | jsoup 1.15.4、opencsv 5.7.1、okhttp / mockwebserver 4.10.0、log4j2-ecs-layout 1.5.0 | 同左 | Boot 3.5.16 の BOM に管理が無い（okhttp は段階 ④ で扱う） |

Boot 3.5.16 の管理版（effective-pom で確認）: Flyway 11.7.2、mysql-connector-j 9.7.0、H2 2.3.232、Lombok 1.18.46。

## コード・設定の変更

| ファイル | 変更 | 理由 |
|---|---|---|
| `pom.xml` | 上記の版変更 | |
| `AppConfig.java` | `RestTemplateBuilder.setConnectTimeout/setReadTimeout` → `connectTimeout/readTimeout`（1 箇所） | 非推奨 API の追従 |
| `application-prod.yml` | `management.endpoint.env.enabled: false` → `access: none` | Boot 3.4 で `enabled` が非推奨、`access` へ移行 |
| `application.yml` | `logging.level.org.seasar.doma.jdbc.UtilLoggingJdbcLogger: WARN` を削除 | doma-spring-boot 2.4.0 の既定が SLF4J ロガーで、このロガー名は効かない。SLF4J 版はロガー名が DAO のクラス名で DEBUG 出力。dev で root を DEBUG にしても SQL ログは出なかったため（Flyway のログのみ）、出力量は従来と同じ |

- DAO の import（`ConfigAutowireable`）は変更不要だった（`org.seasar.doma.boot.ConfigAutowireable` のまま）。
- 既存テストと Flyway マイグレーションは変更していない。
- `spring-boot-properties-migrator` を一時的に追加して dev 起動し、改名・非推奨プロパティの警告が無いことを確認した。確認後に pom から外した。

## 合格条件

| 条件 | コマンド | 結果 |
|---|---|---|
| C1 | `./mvnw -B clean test -DexcludedGroups=playwright` | BUILD SUCCESS、977 件すべて成功（失敗 0・エラー 0・スキップ 0） |
| C2 | `./mvnw -B clean package -DskipTests` | BUILD SUCCESS、`target/fundanalyzer-2.5.23-SNAPSHOT.jar` を生成 |
| C3 | `./mvnw -B test-compile pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs` | BUILD SUCCESS |
| C3 | `./mvnw -B checkstyle:check` | 実行完了、違反 4593 件（段階①後と同数。違反ありで失敗終了） |
| C4 | `spring-boot:run`（dev） | Flyway 33 本すべて適用（v1.0.4 まで）、health UP、`/v3/index` 200、`/v3/corporate?code=9001` 200、起動ログに WARN / ERROR なし。プロセスは停止済み |

| 項目 | 件数 | 段階①後の基準 |
|---|---|---|
| PMD | 2111 | 2111 |
| CPD | 48 | 48 |
| SpotBugs | 170 | 170 |
| Checkstyle | 4593 | 4593 |

## 補足・未実施

- マイグレーションは設計書で 28 本としているが、現在のリポジトリは 33 本（`V1.0.4` まで）。33 本すべてが H2（2.3.232、`MODE=MySQL`）に適用された。
- dev では `/actuator/env` が 404（`exposure.include: "*"` かつ `management.info.env` のみ有効）。prod の `/actuator/env` 非公開は、prod の `exposure.include` に `env` が無いこと、および `access: none` の設定で担保される。prod プロファイルの実起動は MariaDB が要るため未実施。
- MariaDB 10.7.3 の Docker 検証（手順 M）は未実施。Docker デーモンが起動していない（`Cannot connect to the Docker daemon`）。
- 新たに出ている非推奨警告（段階 ④ 以降で扱う予定のもの、本段階では未対応）: `OkHttp3ClientHttpRequestFactory`（main 2 箇所・test 2 箇所）、`AntPathRequestMatcher`（`DevSecurityConfig`）。いずれもコンパイルは通る。
- doma-spring-boot 2.4.0 以降が `doma-slf4j` 3.6.0 を引き、doma-core 3.15.0 と版が揃わないが、動作に問題は出ていない。
- 一部の列だけを持つエンティティへの `select *`（DOMA2238）は、テスト 977 件が通ったため該当 SQL は無いと判断した。

## MariaDB 10.7.3 互換検証（初回）

手順 M に沿い、使い捨ての `mariadb:10.7.3`（Docker、`@@version` は `10.7.3-MariaDB-1:10.7.3+maria~focal`、既定の照合順序は `utf8mb4_general_ci`）に対して、dev プロファイルの実起動で検証した。資格情報は使い捨ての値を環境変数（`SPRING_DATASOURCE_PASSWORD` / `SPRING_FLYWAY_PASSWORD`）で渡し、ファイルには残していない。起動ログ: [stage2-mariadb-boot.log](stage2-mariadb-boot.log)（パスワード・API キーに該当する文字列が無いことを grep で確認済み）。

### 起動方式

- dev プロファイルのまま、起動引数で次を上書きした。prod プロファイルは使っていないため、スケジューラは起動しない。
  - `--spring.datasource.url` / `--spring.flyway.url`（`jdbc:mysql://localhost:3306/fundanalyzer?serverTimezone=Asia/Tokyo…`。パラメータは `application-prod.yml` に合わせた）
  - `--spring.datasource.username` / `--spring.flyway.user`（`root`）、`--spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver`、`--doma.dialect=mysql`
  - `--spring.sql.init.mode=never`、`--spring.h2.console.enabled=false`（dev は H2 前提のため）
- Flyway の `locations` は dev の既定（`db/migration` と `db/dataset`）のまま。dataset の 5 本（V1.0.0〜V1.0.4）が画面確認用の seed を投入する。
- 外部サイトへ出る操作は行っていない。

### 使用された版

| 項目 | 版 |
|---|---|
| Spring Boot / Spring Framework | 3.5.16 / 6.2.19 |
| mysql-connector-j | 9.7.0 |
| Flyway（flyway-core / flyway-mysql） | 11.7.2 |
| Doma（doma-core）/ doma-spring-boot | 3.15.0 / 2.4.0 |
| JDK | 17.0.19 |

版はビルドした jar の `BOOT-INF/lib` と起動ログから確定した。

### Flyway の結果

マイグレーション数は 33 本（`db/migration` 28 本 ＋ `db/dataset` 5 本）。

| 試行 | 結果 |
|---|---|
| 空のスキーマに対して全適用（prod 設定の baseline 無し） | 失敗。`V0.1.0__init_create.sql` の `company` テーブル作成で Error Code 1005（errno 150 "Foreign key constraint is incorrectly formed"）。`SHOW ENGINE INNODB STATUS` の記録は「`industry_id` の型が参照先 `id` と一致しない」 |
| V0.1.0 相当のスキーマを手で用意し、prod と同じ baseline 設定（`baseline-on-migrate=true`、`baseline-version=0.1.0`）で適用 | 成功。V0.1.0 を baseline とし、V0.1.1〜V1.0.4 の 32 本を 0.492 秒で適用（`Successfully applied 32 migrations … now at version v1.0.4`）。`flyway_schema_history` は 33 行 |

- 失敗の原因: `V0.1.0__init_create.sql` は `industry.id` を `BIGINT UNSIGNED`、`company.industry_id` を `INT(10)`（符号あり）で定義しており、外部キーの型が合わない。MySQL / MariaDB は外部キーの列について整数の大きさと符号の一致を要求する。V0.1.0 は Flyway 導入前から本番に存在した DDL を写したもので、本番は `baseline-version: 0.1.0` で V0.1.0 を実行しないため、本番の適用経路には影響しない。空の DB から V0.1.0 を実行する経路（新規環境の構築）でのみ失敗する。本段階の変更はマイグレーションを含まないため、段階 ② に起因するものではない（V0.1.0 は旧版でも同一）。
- 手で用意したスキーマ: 使い捨ての DB に、V0.1.0 の `industry_id INT(10)` だけを `BIGINT UNSIGNED` に置き換えて流した。リポジトリのファイルは変更していない。
- Flyway の DB 判定: `Database: jdbc:mysql://localhost:3306/fundanalyzer?serverTimezone=Asia/Tokyo (MySQL 5.5)`。MariaDB とは判定されず、MySQL 5.5 と表示される。Connector/J が MariaDB のサーバ版を `5.5.5-10.7.3-MariaDB` から `5.5.5` として読むため。未サポート版・版の不一致を示す警告は出ていない。設計書の合格条件「Flyway が DB を MariaDB と判定し警告が出ない」のうち、警告が無い点は満たすが、MariaDB と判定される点は `jdbc:mysql://` の URL では満たされない。`jdbc:mariadb://` と MariaDB 用ドライバへ変えない限り、MySQL として扱われる。
- Actuator の health の db コンポーネントも `database: MySQL` と表示される。

### 起動と health

| 項目 | 結果 |
|---|---|
| `Started FundanalyzerApplication` | 7.828 秒で起動 |
| `http://localhost:8989/actuator/health` | `UP`（db: UP、`database: MySQL`、`validationQuery: isValid()`） |
| 起動ログの WARN / ERROR | Flyway 完了後の起動までは無し |

### 画面の HTTP ステータス（seed 投入済みの DB）

| URL | ステータス |
|---|---|
| `/fundanalyzer/v3/index`、`/v3/index?target=all`、`/v3/index/table`、`/v3/index/9001/summary` | 200 |
| `/v3/corporate?code=9001` | 200 |
| `/v3/edinet-list`、`/v3/edinet-list/table` | 200 |
| `/v3/edinet-list-detail?submitDate=2026-03-27` | 200 |
| `/v3/analysis`、`/v3/analysis/9001/chart`、`/v3/analysis/backtest`、`/v3/analysis/distribution` | 200 |
| `/v3/dashboard` | 200 |
| `/v3/valuation` | 302（`/v3/analysis` へのリダイレクト） |

### 外部へ出ない操作

データの件数（seed 投入後）: company 16、corporate_view 12、document 15、edinet_document 10、analysis_result 15、valuation 5、valuation_view 10、stock_price 87。

| 操作 | ステータス | 結果 |
|---|---|---|
| `GET /v1/update/corporate/view`（バッチ upsert、非同期） | 302 | `corporate_view` が 12 行で更新時刻が更新された。企業 6 社分は「条件を満たさない」業務上の WARN で更新対象外（seed に提出書類が無いため） |
| `GET /v1/update/edinet/view`（バッチ upsert） | 302 | `edinet_list_view` が 4 行で更新時刻が更新された |
| `GET /v1/admin/analysis/recalculate/preview` | 302 | analysis_result=15 件、valuation=5 件 |
| `POST /v1/admin/analysis/recalculate` | 302 | target=15, updated=0, skipped=0, failed=15, valuationUpdated=5。`valuation_view` は 10 行 |
| `GET /v1/admin/valuation/catch-up/preview` | 302 | 対象会社数 10 件 |
| `POST /v3/index/favorite`、`POST /v3/index/star`、`POST /v3/corporate/favorite`（company の更新） | 200 | 例外なし |
| `POST /v1/update/all-done/status`（実在の書類 ID `S0000005`） | 302 | `/v3/edinet-list-detail` へ遷移、エラー無し |
| `POST /v1/update/all-done/status`（存在しない書類 ID） | 500 | `FundanalyzerNotExistException`（書類が存在しない業務例外。SQL エラーではない） |

- POST は `/v3/index` の meta タグ `_csrf` のトークンを `X-CSRF-TOKEN` ヘッダで付与した。
- 再計算の failed=15 は、seed の `analysis_result` に再計算の入力（`financial_statement` 等）が無いための「入力値が存在しないため、再計算をスキップしました」の WARN による。同じ seed と同じ操作を H2（dev 既定）でも実行し、同じ結果（`target=15, updated=0, skipped=0, failed=15, valuationUpdated=5`）になった。DB 方言に起因する差ではない。
- 起動後ログ全体の確認: DOMA のエラーコード（`DOMA` + 数字）、`SQLSyntaxErrorException`、`BadSqlGrammarException`、`DataAccessException` は 0 件。ERROR は上記の存在しない書類 ID による 1 件のみ。WARN は seed 起因の業務上のもの（再計算スキップ 15 件、ビュー更新対象外 10 件、投資指標の突合対象外）。
- `system_event` は 0 件のまま。上記の操作では SystemEvent を記録する経路を通らなかった。

### 確かめていない範囲

- 手順 M の 5 のうち外部へ出る操作（`POST /v1/update/edinet-list`、`/v1/scrape/date`、`/v1/scrape/id`、`/v1/analyze/date`、`/v2/import/stock/date`、`/v2/evaluate`、valuation catch-up の実行）。外部サイトへの実リクエストが出るため。これらに紐づく INSERT（取り込み・スクレイピング結果・株価・評価の登録）と `system_event` の INSERT は MariaDB で未実行。
- seed に入力が無いため、再計算の UPDATE（analysis_result への書き込み）は MariaDB で通っていない。`valuation` の更新（valuationUpdated=5）は通った。
- prod プロファイルでの起動（prod の bind、スケジューラ、Hikari の prod 設定、`/actuator/env` 非公開）。
- 旧 jar との往復検証（段階 ⑤ の範囲）。
- 画面のスクリーンショット。HTTP ステータスのみを記録した。
- 空の DB から V0.1.0 を実行する経路の修正有無。再現手順は「Flyway の結果」の 1 行目のとおり。空の DB に dev 設定で接続して起動するだけで再現する。
