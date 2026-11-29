# 0002: 技術スタック更新方針（Java 25 / Spring Boot 4.1.3 / Doma 3 / Tailwind 4）

- **日付**: 2026-11-28
- **ステータス**: 承認済（2026-11-28、iori-oiso 承認）
- **決定者**: iori-oiso（プロジェクトオーナー）
- **注記**: 「Tailwind 4 は互換設定で 3 系の見た目を保つ」決定は、[設計](../notes/T20261129-tailwind4-defaults.md)により、互換設定を置かず Tailwind 4 の既定値を使う方針へ変更している。ただしダークモードの切替（`@custom-variant dark`）、ボタンの `cursor`、フォーム部品の focus 枠線は機能として残す。本文は決定当時の記録として残す

---

## コンテキスト

Java 17・Spring Boot 3.1.0・Doma 2・Tailwind CSS 3・Node 20 の構成では、Spring Boot 3.x の OSS サポート終了が近く、仮想スレッド・RestClient・record といった現行の標準機能を使えない。個人用の単一サービスで、本番は Windows 11 上の nssm 管理サービス、DB は MariaDB 10.7.3 である。

制約:

1. 本番 DB（MariaDB 10.7.3）は据え置く
2. 画面の見た目と業務ロジックは変えない
3. 既存の外部連携の仕様（EDINET のリダイレクト非追従、レート制限、タイムアウト値、API キーをログ・例外に出さない）を維持する

---

## 決定

| 項目 | 決定 |
|---|---|
| Java | 25（LTS） |
| Spring Boot | 4.1.3。4.2 は対象外 |
| Doma | 3.15.0、doma-spring-boot 3.0.0 |
| HTTP | RestTemplate を RestClient へ。実装は Apache HttpClient 5 |
| 並行処理 | 仮想スレッドを有効化。`@Async` の同時実行数は Boot の設定で 50 に制限 |
| 回復性 | `resilience4j-spring-boot4` を直接利用。Spring Cloud は使わない |
| データ型 | 値クラスとエンティティを record へ |
| フロントエンド | Tailwind CSS 4（3 系の見た目を互換設定で保つ）、Node 26、lucide 1、esbuild 0.28 |
| CI/CD | GitHub Actions（Java 25）。Jenkins 関連ファイルは削除 |
| 本番 DB | MariaDB 10.7.3 据え置き。Docker の `mariadb:10.7.3` で互換を検証 |

### 実施中に変わった決定

- **HTTP 実装は JDK HttpClient ではなく Apache HttpClient 5**: JDK HttpClient の読み取りタイムアウトは、リクエスト開始から本文を読み終えるまでの全体時間に効く。従来の OkHttp の `readTimeout` と Apache HttpClient 5 の `socketTimeout` は無通信時間で測る。EDINET の書類ダウンロード（30 秒）とコードリスト（60 秒）は、受信が進んでいれば全体時間が設定値を超えても完了すべきで、無通信時間で測る実装が要る。Apache HttpClient 5 は Spring Boot が公式にサポートし、依存は Boot の管理版を使う。自動再試行は `RetryTemplate` と二重になるため無効にしている。
- **Spring Cloud を外し `resilience4j-spring-boot4` を直接利用**: Spring Cloud 2025.1.5 のスターターは `resilience4j-spring-boot3` と Jackson 2 を推移依存で引く。その結果、Boot 4 でパッケージが移動したヘルス構成要素（`circuitBreakers` / `rateLimiters`）が `/actuator/health` に出ず、Jackson 2 が優先されて Thymeleaf の `LocalDate` 直列化が失敗した。コードが使うのは Registry と `resilience4j.*` の設定だけで、Spring Cloud の機能は使っていない。
- **`@Async` の上限は自前の Executor Bean ではなく Boot の公式設定**: `spring.threads.virtual.enabled`、`spring.task.execution.simple.concurrency-limit`、`spring.task.scheduling.simple.concurrency-limit` で実現する。スケジューラの直列実行も同じ仕組みで保つ。
- **Tailwind 4 は互換設定で 3 系の見た目を保つ**: 公式の `@tailwindcss/upgrade` でクラス名を移行したうえで、3 系のパレット（sRGB）、角丸・影・行の高さ・`space-y-*` の挙動、枠線色、ボタンの `cursor` を `main.css` と `theme-v3.css` で 3 系の値に戻す。基準画像を更新せずにスクリーンショット回帰テストが 0% 差分で通ることを合格条件にした。lucide 1 のアイコン図形の改訂だけは CSS で埋められないため、その時点で基準画像を撮り直した。

### 対象外とする事項

- **Spring Boot 4.2**: 公開直後で、移行内容を調べきれていないため対象外とする。4.1 の OSS サポート期限は二次情報で 2027-07-31 であり、4.2 への更新は別タスクで判断する。
- 負荷試験・性能試験（個人用の単一利用者のため、仮想スレッドの上限設計とメモリ使用量の実測で代える）。

## 理由

- 標準仕様・公式推奨を優先した。仮想スレッドと同時実行数の制限は Boot の設定、HTTP は Boot が公式にサポートする Apache HttpClient 5、record は言語標準である。
- 見た目と外部連携の仕様を変えないため、特性化テストで現行動作を固定してから置換し、スクリーンショット回帰テストを基準に移行した。
- Java 25 への切替は Boot 3.5 化と段階を分けた。失敗の原因を切り分けるためである。

## 影響

### ポジティブ

- サポート期間内の Java・Spring Boot に載り、依存ライブラリの既知脆弱性が減る
- リクエスト処理と `@Async` が仮想スレッドで動き、プラットフォームスレッド数に縛られない。`@Async` には同時実行数の上限 50 を設ける（従来は上限が効いておらず、新たに課す制限である。上限を超えた呼び出しは呼び出し側が待機する）
- record 化で値クラスの定型コードが減る

### ネガティブ・運用上の注意

- 本番サーバの JDK をシステム全体で Java 25 へ切り替える必要がある。旧 JAR（Boot 3.1.0）は Java 25 で動かない見込みで、`pipeline.yml` の自動ロールバックは JAR だけを戻すため、JDK 切替後は手動でロールバックする（JDK・`start.bat`・JAR・DB を一組で戻す）
- `logging.level.org.apache.hc` を DEBUG 以下にすると EDINET の API キーを含む URL がログに出る。上げない
- スクリーンショット回帰テストの基準画像は、撮影した macOS の Chromium でのみ一致する
- `pipeline.yml` の `release` ジョブ（self-hosted runner）の action は、runner の版（Node 24 ランタイムは Actions Runner v2.327.1 以上）を確認するまで更新していない

## 関連

- 関連判断記録: [ADR-0001](ADR-001-screen-renewal-stack.md)（画面層のスタック。版の前提は本 ADR が更新する）
- 関連ドキュメント: [技術スタック更新の設計](../notes/T20261127-modernize-stack.md)

## 更新履歴

| 日付 | 版 | 変更者 | 内容 |
|---|---|---|---|
| 2026-11-28 | 1.0 | iori-oiso + AI（Claude Sonnet 5.5） | 初版作成 |
| 2026-11-29 | 1.1 | iori-oiso + AI（Claude Fable 5.2） | 状態欄に注記を追加し、Tailwind 4 の互換設定の決定が既定値へ移す方針に変わったことを示した（本文は変更なし） |
