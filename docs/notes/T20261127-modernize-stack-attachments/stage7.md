# 段階 ⑦-a record 化（Doma エンティティ以外）証跡

実行環境: OpenJDK 25（Homebrew `openjdk@25`）/ Spring Boot 4.1.3 / Maven Wrapper。

## 結果の要約

| 条件 | 結果 |
|---|---|
| record 化した型 | 9 型（入れ子の `Metadata.Parameter`・`Metadata.ResultSet` を含めて 11 型） |
| C1 | 1074 件成功（1071 + 追加 3） |
| C2 | BUILD SUCCESS |
| C3 | PMD 2111 / CPD 47 / SpotBugs 177 / Checkstyle 4484 |
| C4 | Flyway 33 本、health UP、主要画面 200、起動ログに SpEL / Thymeleaf の例外なし |
| 画面の前後比較 | 17 画面中 16 件が正規化後に完全一致、1 件は `Map.of` の順序差（後述） |

## 一覧（Lombok 使用 38 ファイルの分類）

| 型 | 分類 | 理由・備考 |
|---|---|---|
| `config.AnalysisCoefficient` | record 化 | 追加コンストラクタ（2 引数）を残した |
| `config.RestClientProperties` | record 化（外側のみ） | `@ConfigurationProperties` のコンストラクタバインド。`@Configuration` を外し `AppConfig` の `@EnableConfigurationProperties` で登録。入れ子の `Settings` は、テストが setter で組み立てるため可変クラスのまま |
| `client.edinet.entity.response.EdinetResponse` | record 化 | `@JsonProperty` はコンポーネントへ付与 |
| `client.edinet.entity.response.Metadata`（`Parameter`・`ResultSet` を含む） | record 化 | 同上 |
| `client.edinet.entity.response.Results` | record 化 | 27 コンポーネント。Optional を返す 4 つの getter（`getEdinetCode` など）は本体に残した |
| `domain.jsoup.bean.FinancialTableResultBean` | record 化 | `of` と `ofTdList` を維持。`getSubject`・`getPreviousValue`（Optional）は残した |
| `domain.value.Document` | record 化 | Optional getter 4 つと `getFsDocumentPath`・`isTarget` を残した。`isRemove` はコンポーネント名のまま |
| `domain.value.FinanceValue` | record 化 | `of` を維持。Optional getter 11 件を残した |
| `domain.value.Stock` | record 化 | `of` を維持。Optional getter 4 件を残した |
| `domain.value.AnalysisResult` | record にしない | 複数のコンストラクタが財務値から派生値を計算して代入する。record の正準コンストラクタに寄せると構造が変わる。現状は `@Getter` のみで同一性比較 |
| `domain.value.IndicatorValue` | record にしない | 同上（計算するコンストラクタ） |
| `domain.value.AverageInfo` | record にしない | `AnalyzeInteractor` が setter で値を詰める |
| `domain.value.CorporateValue` | record にしない | 同上 |
| `domain.value.EdinetDocument` | record にしない | `EdinetDocumentSpecification` が setter で組み立てる |
| `web.model.FinancialStatementInputData` | record にしない | Spring MVC のフォームバインド（`@ModelAttribute` 相当）が setter に依存。primitive `long` の欠損時の挙動が変わりうる |
| `web.view.model.corporate.CorporateViewModel` | record にしない | `ViewService` が `setFavorite` / `setStar` を呼ぶ |
| `client.csv.bean.EdinetCsvResultBean` | record にしない | OpenCSV が引数なしコンストラクタと setter を要求 |
| `domain.value.BsSubject` / `PlSubject` | record にしない | `Subject` を継承 |
| `domain.domain.entity.transaction.Flag` | record にしない | enum |
| `client.jsoup.JsoupClient` / `domain.domain.jsoup.XbrlScraping` / `client.log.FundanalyzerLogClient` | 対象外 | Lombok は `@Log4j2` / `val` の利用で、値クラスではない |
| `BsSubjectEntity`（継承）、`CompanyEntity`、`ScrapingKeywordEntity`、`AnalysisResultEntity`、`DocumentEntity`、`EdinetDocumentEntity`、`FinancialStatementEntity`、`InvestmentIndicatorEntity`、`MinkabuEntity`、`StockPriceEntity`、`StockPriceLatestTargetDateEntity`、`SystemEventEntity`、`ValuationEntity`、`CorporateViewBean`、`ValuationViewBean` | エンティティなので後段（⑦-b・⑦-c） | `BsSubjectEntity` は継承のため最後まで残す |

## 書き換えの要点

- getter は `getFoo()` から `foo()` へ、コンパイラの指摘位置に従って機械的に書き換えた（本体 / テストとも）。Optional を返す getter は名前を変えていない。
- Thymeleaf: これらの型を直接参照するテンプレートは無く（画面 DTO 経由）、変更なし。
- `Results` をテストで組み立てるため、検証に使う 5 項目だけを指定する `ResultsFixture`（テスト側）を追加した。

## 既存テストを変えた箇所と理由

- getter のアクセサ名の書き換え（`getX()` から `x()`）。
- `Results` / `EdinetResponse` / `Metadata.ResultSet` / `Metadata` の組み立てを、setter から `ResultsFixture.of(...)` とコンストラクタへ変更（record は setter を持たないため）。設定する値と断言は同じ。
- `AsyncSchedulingConfigTest`: `@Import({AppConfig.class, RestClientProperties.class})` を `@Import(AppConfig.class)` へ。`RestClientProperties` は `AppConfig` の `@EnableConfigurationProperties` で登録されるため（二重登録で Bean が 2 つになる）。

## 追加テスト

- `RestClientPropertiesBindingTest`（2 件）: application.yml の値と、プロパティ上書きの値がコンストラクタバインドで入る。
- `EdinetResponseJsonTest`（1 件）: `docID`・`JCN`・`parentDocID` を含む実キーが入り、未知のキーは無視される（Jackson 3）。EDINET 応答の既存テスト（`EdinetClientTest`）も通る。

## equals / hashCode / toString

- `@Value` 由来の型（`Document`、`FinanceValue`、`Stock`、`FinancialTableResultBean`）と、`@Data` 由来の `EdinetResponse` / `Metadata` / `Results` は、全フィールドの equals / hashCode のまま意味は同じ。
- `AnalysisCoefficient` と `RestClientProperties` は、元が `@Getter`（同一性比較）/ `@Data`。`AnalysisCoefficient` は値比較に変わる。`Map` のキーやキャッシュキーとしての利用は無い。
- toString の書式（`Foo(a=1)` から `Foo[a=1]`）に依存するテスト・ログの断言は無い（grep で確認）。

## 静的解析の増分（基準 PMD 2111 / CPD 47 / SpotBugs 170 / Checkstyle 4587）

- PMD: 初回は +6（`FinancialTableResultBean` 内の自己名修飾 `UnnecessaryFullyQualifiedName`）。修正して 2111。
- SpotBugs: +7。内訳は record の List / Map コンポーネントに対する `EI_EXPOSE_REP`（`EdinetResponse` 1・`RestClientProperties` 1・`Stock` 2）と `EI_EXPOSE_REP2`（`EdinetResponse` 1・`RestClientProperties` 1・`Stock` 2）、`JsoupClient` の `EI_EXPOSE_REP2` が 3 から 2（-1）。Lombok 生成の accessor は解析対象外だったため、record の明示的な accessor が新たに検出された。防御的コピーは振る舞いを変えるため入れていない。
- CPD: 47 のまま。Checkstyle: 4484（-103）。

## C4 と画面の前後比較

- `git archive HEAD` を scratchpad に取り出して jar を作り（ポート 18889 / 18989）、変更後（spring-boot:run、8889 / 8989）と同時に起動した。Flyway 33 本適用、health UP。
- 比較対象 18 本: `/v3/index`、`/v3/index/table`、`/v3/index/filter-setting`、`/v3/index/{9001,9008}/summary`、`/v3/corporate`（3 パターン）、`/v3/edinet-list`、`/v3/edinet-list/table`、`/v3/edinet-list-detail?submitDate=2026-03-25`、`/v3/analysis`、`/v3/valuation`（302 で同じ）、`/v3/analysis/9001/chart`、`/v3/analysis/backtest`、`/v3/analysis/distribution`、`/v3/dashboard`、`/v3/dashboard/kpi`。すべて前後で同じステータス。
- CSRF トークン・nonce・時刻・ポートを正規化して比較し、`/v3/analysis/backtest` を除く全てが完全一致。
- `/v3/analysis/backtest` の `data-points` は、キーの並びが `{y,x}` と `{x,y}` で違う。生成元は `AnalysisPresenter` の `Map.of("x", ..., "y", ...)` で、`Map.of` の反復順は JVM 起動ごとにソルトで変わるため、今回の変更とは無関係。値は同じ。
- 起動後ログに SpEL / Thymeleaf の例外なし。プロセスは停止済み。外部サイトへの実リクエストは出していない。

# 段階 ⑦-b エンティティ record 化の試作 証跡

## 結果: 成立

- 前提: 既存の record エンティティ 4 件（`IndustryEntity`、`PlSubjectEntity`、`ViewFilterSettingEntity`、`EdinetListViewBean`）には DAO テストが無かったため、record 化の前に追加して通した（`IndustryDaoTest`、`PlSubjectDaoTest`、`ViewFilterSettingDaoTest`、`EdinetListViewDaoTest` 各 1 件）。
- 試作: `SystemEventEntity`（IDENTITY 生成キー・登録）と `ValuationEntity`（係数再計算 SQL・Optional getter 3 件）。候補は設計書のまま変えていない。
- record 化の**前**に現行実装へ追加して通したテスト: `SystemEventDaoTest.insertReturnsGeneratedKey`（生成キーが `Result<E>` の entity に入り、再取得した値と equals）、`ValuationDaoTest`（登録・`Result<E>` の entity の生成キー・`selectByUnique` / `selectByCode` / `selectAll` / `selectByCodeAndSubmitDate`・`updateGrahamIndexById`）。
- record 化後、上記と `RecalculationSqlIntegrationTest` がアサーションの変更なし（アクセサ名の書き換えのみ）で通った。全テスト 1080 件成功（1074 + 追加 6）。

## 確かめられた Doma 3 の挙動

- `@Entity(immutable = true)` の record で、`@Id @GeneratedValue(strategy = IDENTITY)` のコンポーネントに、`insert` の `Result<E>.getEntity()` で生成キーが入る。
- `@Column(updatable = false)` のコンポーネント（`createdAt`）は `@Update` で更新されない（`EdinetListViewDaoTest`）。
- record 本体に残した追加メソッド（`Optional<X> getFoo()`、`getEventTypeEnum()`、静的ファクトリ）は Doma に影響しない。
- SQL ファイルは `/*%expand*/*` と引数名の参照のみで、エンティティのプロパティ名を参照する式は無く、SQL ファイルの編集は不要。

## 書き換え

- 呼び出し元の getter は、コンパイラの指摘位置に従い機械的に `getFoo()` から `foo()` へ書き換えた。Optional getter（`ValuationEntity` の `getStockPriceId` / `getInvestmentIndicatorId` / `getGrahamIndex`）は名前を変えていない。
- `@Value` 由来の equals / hashCode / toString は全フィールドが対象で、record と同じ意味。

# 段階 ⑦-c エンティティ全件 証跡

## バッチ 1（master）: `CompanyEntity`、`ScrapingKeywordEntity`

- record 化。`CompanyEntity.getCode()`（Optional）と `ScrapingKeywordEntity` の Optional getter 2 件は名前を変えずに残した。静的ファクトリと定数 `OTHER_INDUSTRY_ID` は本体に残した。
- 追加テスト: `CompanyDaoTest`（登録・検索 3 種・`excludeNull` 更新で他列と `createdAt` が保たれる）、`ScrapingKeywordDaoTest`。既存の `CompanyEntityTest` も通る。

## バッチ 2（view）: `CorporateViewBean`、`ValuationViewBean`

- record 化。`@Id` の複合キー（`CorporateViewBean` は `code` と `latestDocumentTypeCode`）と `@Column(updatable = false)` はコンポーネントへ付与。Optional getter（`CorporateViewBean` 32 件、`ValuationViewBean` 3 件）は名前を変えずに残した。`CorporateViewBean.of()` と `of(viewModel, now)` は維持（入力の `CorporateViewModel` は可変クラスのまま）。
- 追加テスト: `CorporateViewDaoTest`、`ValuationViewDaoTest`（登録・検索・更新、Optional getter の値と空、`createdAt` が更新されない）。view テーブルの `code` 列は 4 桁のため、テストの会社コードは 4 桁。

## バッチ 3（transaction その 1）: `AnalysisResultEntity`、`FinancialStatementEntity`、`InvestmentIndicatorEntity`、`MinkabuEntity`

- record 化。Optional getter（`AnalysisResultEntity.getRimValue`、`FinancialStatementEntity.getCompanyCode` / `getValue`、`InvestmentIndicatorEntity` の 3 件、`MinkabuEntity` の 5 件）は名前を変えずに残した。`of(...)` の検証ロジック（四半期種別が無いと例外）は維持。
- 追加テスト: `AnalysisResultDaoTest`（生成キー・検索・係数更新 SQL）、`FinancialStatementDaoTest`（生成キー・検索 3 種）、`MinkabuDaoTest`。`RecalculationSqlIntegrationTest` も通る。

## バッチ 4（transaction その 2）: `StockPriceEntity`、`StockPriceLatestTargetDateEntity`、`EdinetDocumentEntity`

- `StockPriceEntity`・`StockPriceLatestTargetDateEntity`: record 化。`StockPriceEntity` の Optional getter 11 件は名前を変えずに残した。
- `EdinetDocumentEntity`: 全フィールドが `private`（final でない）で、引数なしコンストラクタと setter（コメント「for test」）を持っていたが、setter の呼び出しは `EdinetDocumentSpecificationTest` のみだった（本体の `setXxx` 呼び出しは別型 `EdinetDocument` 向け）。record 化し、`@NoArgsConstructor` と setter を削除、`getDocId` / `getDocTypeCode` / `getSubmitDateTime` は `docId()` などへ。Optional getter 5 件は残した。テストは検証に使う 4 項目だけを指定する `EdinetDocumentEntityFixture`（テスト側）に置き換えた。設定する値と断言は同じ。
- 追加テスト: `StockPriceDaoTest`（生成キー・検索 7 種・`excludeNull` 更新・削除）、`InvestmentIndicatorDaoTest`（書き込み用 DAO が無いため行は JDBC で投入して参照系を確認）、`EdinetDocumentDaoTest`（生成キー・全列・件数）。

## バッチ 5: `DocumentEntity`（`@Builder`）

- record 化。`builder()` の呼び出しは本体 13 箇所とテスト 23 箇所あり、19 引数のコンストラクタへ置き換えると可読性が落ちて引数の取り違えも起きやすいため、record に Lombok の `@Builder` を付けて `builder()` の API をそのまま保った（未指定の項目は従来どおり null）。Doma の注釈処理と共存し、`DocumentDaoTest` を含む全テストが通る。Optional getter 6 件は名前を変えずに残した。
- 既存の `DocumentDaoTest` が登録・検索・更新を確認している。

## record にしなかったエンティティ

- `BsSubjectEntity`: `Subject` を継承するため対象外（設計どおり）。

## 全テスト（⑦-c 完了時点）

- `./mvnw -B clean test -DexcludedGroups=playwright`: 1090 件成功（1074 + 追加 16）。

## 最終確認（⑦-b・⑦-c）

実行環境: OpenJDK 25 / Spring Boot 4.1.3。

| 条件 | 結果 |
|---|---|
| C1 | 1090 件成功 |
| C2 | BUILD SUCCESS |
| C3 | PMD 2111 / CPD 47 / SpotBugs 177 / Checkstyle 4144（基準 4478 から -334）。PMD・CPD・SpotBugs は基準と同数 |
| C4 | Flyway 33 本、health UP、主要画面と fragment が 200、起動後ログに Doma / SpEL / Thymeleaf の例外なし |

- 更新操作（`GET /v1/update/corporate/view`・`/v1/update/edinet/view`、再計算 preview（`/v1/admin/analysis/recalculate/preview`、`/v1/admin/valuation/catch-up/preview`）、`POST /v1/admin/analysis/recalculate`、`/v3/index` と `/v3/corporate` の favorite・star トグル）が通る。ビュー更新の WARN（条件を満たさない企業の `FundanalyzerNotExistException`、20 件）は、`git archive HEAD` の変更前アプリで同じ操作をした場合と同数（WARN 32、ERROR 0）。
- 画面の前後比較: ⑦-a と同じ 18 本を、変更前（ポート 18889 / 18989）と変更後で比較した。ステータスは全て同じ。CSRF トークン・nonce・時刻・ポートを正規化すると 17 本が完全一致し、`/v3/analysis/backtest` は `data-points` のキー順のみ異なる（`Map.of` の反復順）。キーを整列した値は一致。
- SQL ファイル（META-INF 配下）の変更はなし。エンティティのプロパティ名を参照する式が無いため。既存 Flyway マイグレーションは未編集。
- Lombok の依存は削除していない（`DocumentEntity` の `@Builder` ほか、`@Log4j2` 等の利用が残る）。
