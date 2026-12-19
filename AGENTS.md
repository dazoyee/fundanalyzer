# AGENTS.md

EDINET の有価証券報告書（XBRL）と株価サイトのスクレイピング結果から企業価値を算出し、Web 画面で可視化する Spring Boot アプリケーション。
概要・画面の一覧・プロファイルは [README.md](README.md)、開発の手順と規約は [CONTRIBUTING.md](CONTRIBUTING.md)、セキュリティの方針は [SECURITY.md](SECURITY.md) を参照する。

## 開発と検証

環境構築・ビルド・テスト・dev 起動のコマンドは [CONTRIBUTING.md](CONTRIBUTING.md) の「開発環境の構築」「ビルド・テスト・静的解析」に従う。
変更を完了とする条件は、次のテストが成功すること（CI の `ci` ジョブと同じ）。

```bash
./mvnw test -DexcludedGroups=playwright
```

- `mvn` ではなく `./mvnw` を使う。ビルドに使う Maven と Node の版を Wrapper と `pom.xml` で固定しているため。
- テストが通ったら dev で起動し、`http://localhost:8889/fundanalyzer/v3/index` を開いて画面が出ることを確かめる。コンテキストの起動失敗・Bean の解決失敗・YAML の不整合は単体テストでは検出できないため。
- 画面（テンプレート・CSS・JS）を変えたら、CI から除外している Playwright テストも手元で実行する。CI の成功では見た目の崩れを検知できないため。コマンドは CONTRIBUTING.md の「ビルド・テスト・静的解析」にある。
- `MobileScreenshotRegressionTest` の基準画像は、撮影した macOS の Chromium でのみ一致する。別の OS で失敗しても基準画像を黙って撮り直さない。撮り直すのは見た目を意図して変えたときだけで、差分を目視してから採用する（手順はテストクラスの Javadoc）。
- `./mvnw checkstyle:check` は既存コードの指摘で失敗する。成功を完了条件にせず、変更したファイルの指摘を増やさない。PMD・SpotBugs・JaCoCo も CI に無く、完了条件にしない。
- 既存のテストを、失敗を通すために書き換えない。仕様が変わったときだけ、その理由を添えて直す。

## 危険操作

- 変更は `main` から切った作業ブランチで行い、`main` 向けの PR にする。ユーザーの明示的な指示なしに PR をマージしない・`main` へ直接 push しない。`main` は承認 1 件と `ci` の成功を必須とし、force push と削除を禁じるブランチ保護をかけている（管理者にも適用）。
- force push・公開済みコミットの書き換え（`--amend`・rebase）をしない。`--no-verify` でフックを飛ばさない。
- リリース（`pipeline.yml` を `workflow_dispatch` で `version` を指定して実行し、タグと GitHub Release を作る）は、ユーザーの明示的な指示があるときだけ行う。公開した Release は上書きしない運用で、版は取り消せないため。
- [.github/workflows/pipeline.yml](.github/workflows/pipeline.yml) の `release` ジョブとトリガー・権限は、変更する前に人の承認を得る。PR から `contents: write` や Release の作成が動く条件にしない。
- 本番の DB（MariaDB）へは書き込まない。更新・削除の SQL が要るときは手順として書いて渡し、人が確かめて実行する。
- 本番への配置（`release/deploy.ps1`）・`release/start.bat` によるサービスの起動・`release/tool/` のサービス登録と削除など、本番ホストを操作するスクリプトをエージェントが実行しない。

## 構成

ルートパッケージは `github.com.ioridazo.fundanalyzer`。クリーンアーキテクチャ風の分離を崩さない。

```
client/      … 外部I/O（EDINET API, jsoup スクレイパ, CSV, ログ）
config/      … Spring設定・Bean定義
domain/
  usecase/      … ユースケースのインタフェース（XxxUseCase）
  interactor/   … ユースケースの実装（XxxInteractor implements XxxUseCase）
  service/      … ドメインサービス
  domain/
    entity/         … Doma エンティティ（master / transaction / view）
    dao/            … Doma DAO（@Dao）
    specification/  … ドメインルールの集約点
  value/        … 値オブジェクト
web/
  controller/   … 業務エンドポイント
  presenter/    … 画面表示用 Thymeleaf エンドポイント
  scheduler/    … 定時バッチ（prod のみ起動）
  view/model/   … 画面DTO
exception/   … 業務例外
```

- **依存方向**: `web` → `domain.usecase`（interface）→ `domain.interactor`（impl）→ `domain.service` / `specification` → `dao` / `client`。Controller / Scheduler / Presenter から DAO や client を直接呼ばない。
- **ユースケースの追加**: `XxxUseCase`（interface）と `XxxInteractor`（impl）の対で追加する。
- **画面**: 各画面は 2 エンドポイント方式（HTML 全体 + htmx fragment の部分更新）で統一する。`web/presenter/*Presenter.java` が `src/main/resources/templates/*-v2.html` にバインドする。`/v3/valuation` は `/v3/analysis` へのリダイレクトだけを残している。
- **設定ファイル**: `src/main/resources/application.yml`（共通）と `application-dev.yml` / `application-prod.yml`。
- **アーキテクチャの決定**: [docs/adr/](docs/adr/) にある。ADR は決定当時の記録で、現在の仕様はコードと本書・CONTRIBUTING.md を正とする。

### 主要ユースケース

| ユースケース | 役割 |
|---|---|
| `CompanyUseCase` | EDINET 企業一覧（CSV）取り込み・マスタ更新 |
| `DocumentUseCase` | 提出書類一覧の取得・ダウンロード・解凍・対象判定 |
| `ScrapingUseCase` | XBRL から BS/PL/CF の数値抽出（jsoup + キーワード照合） |
| `AnalyzeUseCase` | 財務数値から企業価値・理論株価を算出 |
| `StockUseCase` | 各種株価サイトからの株価取得 |
| `ValuationUseCase` | 株価とバリュエーション指標の評価（Graham 等） |
| `ViewCorporateUseCase` / `ViewEdinetUseCase` / `ViewValuationUseCase` | 画面表示用ビューの集計 |
| `SystemEventUseCase` | システムイベント（エラー・警告）の記録とダッシュボード表示 |

## 永続化（Doma + Flyway）

- マイグレーションは `src/main/resources/db/migration/V*.sql`。既存ファイルは編集せず、新しい版を追加する。適用済みの DB でチェックサムが合わなくなるため。
- `src/main/resources/db/baseline/B0.4.8__baseline.sql` は編集しない。空の DB にだけ適用される baseline migration で、`prod` の `spring.flyway.locations` にだけ含める。`V0.1.0` は空の MariaDB に流すと外部キーの型不一致で失敗するが、これも編集せず B で回避している。経緯と手順は CONTRIBUTING.md の「空の DB からの構築と検証」を参照する。
- マイグレーションは MariaDB（本番）と H2（dev・test）の両方で通る構文で書く。
- DAO は `domain/domain/dao/{master|transaction|view}/` に置き、SQL は Doma の規約どおり `src/main/resources/META-INF/github/...` の対応するパスに置く。
- 対象外とする企業・業種・書類タイプなどは `app.config.scraping.*` などの設定に集約し、コードに直書きしない。
- zip 展開の上限は `app.config.scraping.decode-limit.*` で設定する。超過は `FundanalyzerZipLimitException`（書類は `decoded=ERROR`）になる。
- 企業価値算出の係数（営業利益倍率・流動負債比率・資本コスト）は `industry` マスタの列で管理し、`IndustrySpecification.resolveCoefficient()` で解決する。
- **係数を変更したら必ず一括再計算を実行する**: 分析結果・評価は全期間を常に現行係数で一貫させる。係数のマイグレーションを適用した後、`POST /v1/admin/analysis/recalculate` で過去分の `analysis_result` と `valuation` を再計算する。新旧の係数の混在は許容しない。
- BPS/EPS/ROE/ROA・PER/PBR・グレアム指数などの係数に依存しない指標は永続化せず、財務諸表値と株価から表示時に計算する。
- `/v3/index` の表示期間は DB の `view_filter_setting.corporate_size` が実効設定で、`app.config.view.corporate.size` という設定は存在しない。

## 外部サイトへの通信

EDINET（API と書類のダウンロード）と株価サイト（日経・kabuoji3・minkabu・Yahoo Finance）へ実通信する。接続先は `app.config.rest-client.*.base-uri`。

- テストは実サイトへ通信しない。HTTP クライアントのテストは `MockWebServer`、スクレイピングのテストは `src/test/resources` の保存済み HTML で行う。`JsoupClientTest` の「実際に〜を取得する」テストは `@Test` をコメントアウトして無効にしてあり、有効にしてコミットしない。
- dev プロファイルでもスケジューラ以外の取得系の操作（`/v1/scrape/*`・`/v1/import/stock/*`・`/v2/import/stock/*`・EDINET 一覧の更新）は実サイトへ通信する。動作確認で呼ばない。相手先のレート制限と利用規約に触れるため。
- `prod` プロファイルで起動するとスケジューラが外部へ通信する。検証で起動するときは CONTRIBUTING.md の「空の DB から構築する」のとおり `base-uri` をすべて到達できないアドレスに上書きする。
- `client/edinet`・`client/jsoup` は Resilience4j の CircuitBreaker + RateLimiter で保護している。スクレイピング先を追加するときは、`application.yml` の `resilience4j.circuitbreaker.instances.*` と `resilience4j.ratelimiter.instances.*` に設定を足し、`recordFailurePredicate` を実装する（手本は `EdinetClient.RecordFailurePredicate`）。

## 落とし穴

- **record 優先**: 値クラス・エンティティは `record` で書く。Lombok が残っているのは可変クラス・ログ出力などの一部だけで、新規の値クラスには使わない。
- **`@Cacheable` は同一クラス内の呼び出しでは効かない**: プロキシを通らないため、`this` 経由の呼び出しは毎回実行される（Specification から自クラスの `inquiryXxx()` を呼ぶ場合など）。全社ループの中では、取得済みの一覧を引数で渡す。
- **Doma のアノテーションプロセッサ**: `doma-processor` は `maven-compiler-plugin` の `annotationProcessorPaths` で lombok の次に指定している。順序を変えない。
- **Tailwind**: 旧版の見た目を保つ互換設定は置かず、既定値（パレット・`shadow-xs` / `shadow-sm`・`rounded-sm`・`space-y`）に従う。枠線の既定色は `currentcolor` のため、`border` / `divide` には色クラスを併記する。ダークモードは html の `.dark`（`@custom-variant dark`）で切り替え、OS 設定には追従しない。フォーム部品の focus 枠線はクラス（`focus:border-blue-600` など）で指定する。
- **`release/start.bat`**: CP932 + CRLF。編集するときは UTF-8 へ変換して直し、CP932 + CRLF へ戻す。そのまま編集すると文字化けし、本番のサービスが起動しなくなる。
- **dev の seed**: seed（`db/dataset`）は固定日付のため、`application-dev.yml` と `db/dataset` のマイグレーションで表示期間を広げている。表示期間を狭めると dev の画面にデータが出なくなる。
- **`develop/document/*.drawio`**: ER 図・フローチャート・アプリ構成図。アーキテクチャを変えたら更新する。
- **スケジューラ**: `prod` プロファイルでのみ起動する。実行時刻は `app.scheduler.hour.*`。
- **外部 API で止まったとき**: Actuator の `circuitBreakers` と `rateLimiters` を見る。ログの設定は `log4j2-spring.xml` / `log4j2-spring-dev.xml`。

## セキュリティ

- アプリケーション層では認証を行わない（全リクエスト `permitAll`）。アクセス制御はネットワーク境界に委ね、セキュリティヘッダーと CSRF 保護だけをアプリケーション層で維持する。認証を足したり、ヘッダーや CSRF 保護を外したりしない。
- `logging.level.org.apache.hc` を DEBUG 以下にしない。EDINET の API キーを含む URL がログに出る。
- `release/env`（API キー・DB の資格情報）は読まない・commit しない。項目は `release/env.example` で確かめる。
- 公開リポジトリのため、コード・文書・コミットメッセージに資格情報・本番ホストの名前・本番 DB のデータを書かない。

## 個人のローカル指示

@AGENTS.local.md

`AGENTS.local.md` があれば読んで従う。各自が置く個人用のファイルで、commit しない。
