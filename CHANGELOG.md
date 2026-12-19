# Changelog

このプロジェクトの注目すべき変更を記録する。
フォーマットは [Keep a Changelog](https://keepachangelog.com/ja/1.1.0/) に準拠し、
バージョン管理は [Semantic Versioning](https://semver.org/lang/ja/) に従う。

---

## [Unreleased]

## [2.6.2] - 2026-12-17

### Changed
- リリースを GitHub Release（JAR と SHA-256）として公開し、本番へは `release/deploy.ps1` で配置する方式に変更。配置先は `C:\apps\fundanalyzer`。配置に失敗したときは元の JAR に戻して起動する
- 本番の起動スクリプト（`release/start.bat`）の JVM ヒープを、初期 256MB・最大 512MB に変更

### Security
- Logstash の設定の DB のパスワードを、環境変数 `DB_PASSWORD` の参照に変更

## [2.6.1] - 2026-11-30

### Added
- 空の MariaDB から構築するための初期スキーマ（Flyway の baseline migration `B0.4.8`）。本番用の `locations` にだけ追加し、履歴のある DB では適用されない。業種・科目・スクレイピングのキーワードのマスタを含む
- zip 展開の上限（展開後の総サイズ 500MB、エントリ数 10,000。`app.config.scraping.decode-limit.*` で変更できる）
- ダウンロード済みで未解凍の書類を、次回の処理で再解凍する経路

### Changed
- Tailwind CSS 3 系の見た目を保つ互換設定を外し、Tailwind 4 の既定値へ移行。配色がわずかに変わり、一部の画面で行の高さと余白が変わる。影と角丸、ボタンのカーソルは従来どおり
- 書類のダウンロードと解凍を一時ファイル経由に変更。通信の途中切断などの一時的な失敗は、エラーで固定せず次回の処理で再試行する
- 企業一覧・書類一覧・分布の集計で、業種マスタを 1 回だけ読むように変更（画面の応答時間の改善）
- dev の表示期間の設定を広げ、seed の日付が古くなっても画面にデータが表示されるように変更

### Fixed
- 書類のダウンロードが途中で切れたとき、欠けた zip が取得済みとして扱われる問題

### Security
- zip 展開で、展開先の外へ出るエントリ（親ディレクトリへの遡り、絶対パス）を拒否

## [2.6.0] - 2026-11-29

### Changed
- 実行環境を Java 25 へ変更。`release/start.bat` は JDK をフルパスで指定する（Windows のサービスは、OS を再起動するまでシステムの PATH の変更を反映しないため）
- Spring Boot 4.1.3、Doma 3.15.0、Maven 3.9.16 へ更新
- EDINET・株価サイト向けの HTTP クライアントを RestClient（Apache HttpClient 5）へ変更。タイムアウト値とリダイレクト非追従の挙動は従来どおり
- 仮想スレッドを有効化。非同期処理の同時実行数を 50 に制限し、スケジューラは直列実行を維持
- 値クラスと Doma エンティティを record へ変更
- フロントエンドを Node 26、Tailwind CSS 4、lucide 1 などへ更新。画面の見た目は維持し、アイコンの図形のみ lucide の改訂に従う

### Removed
- 未使用のトレーシング依存（OpenTelemetry / Zipkin）と Spring Cloud の BOM
- `release/start.bat` と `release/env.example` の Elastic APM エージェントの指定

### Security
- Apache HttpClient のログを warn に固定（DEBUG では EDINET の API キーを含む URL が出力されるため）

## [2.5.22] - 2026-11-27

### Fixed
- 前回値との乖離警告で、四半期種別の異なるレコードどうしを比較していた問題
- 金額単位の識別で、括弧・コロン・空白の表記揺れを吸収できなかった問題

### Security
- 既定ユーザーの自動生成を無効化し、起動時にパスワードをログへ出力しないように変更

## [2.5.21] - 2026-11-27

### Changed
- 株価取得先へのアクセス頻度を抑制

### Fixed
- 上場状況を確認できない銘柄が株価取得の対象から外れる問題（除外せずに取得を続ける）

## [2.5.20] - 2026-11-27

### Changed
- EDINET との通信でリダイレクトを追わず、3xx 応答と zip 以外の応答を原因が分かる形の失敗として扱う

### Security
- リダイレクト応答の例外に、応答本文と生の `Location` を含めないように変更

## [2.5.19] - 2026-11-27

### Changed
- 企業一覧の取り込みで、EDINET コードリストを直接ダウンロードする方式に変更

### Removed
- Selenium 連携

## [2.5.18] - 2026-11-27

### Fixed
- 送信先のない Zipkin へトレースを送信し続ける問題

## [2.5.17] - 2026-11-27

### Fixed
- EDINET API の接続先を新しいホストへ変更

## [2.5.16] - 2026-08-23

### Fixed
- 半期報告書の期末が事業年度末と一致する場合に扱えない問題

## [2.5.15] - 2026-08-23

### Changed
- システムイベントの表示条件を、件数から期間に変更

## [2.5.14] - 2026-08-22

### Added
- ホームダッシュボード画面（`/v3/dashboard`）

### Changed
- 会社一覧のシステムイベントを、サマリと集約表示に変更

### Fixed
- `document_period` の NULL 判定の誤り
- 財務諸表バリデーション警告の誤検知

## [2.5.13] - 2026-07-21

### Added
- 株式総数の警告に、提出日基準を優先したことによる想定内の乖離である旨の注記

## [2.5.12] - 2026-07-21

### Changed
- 銘柄詳細の株価予想テーブルをスクロール枠に固定
- 本番の DB 接続プールの最大接続数を 30 から 50 に引き上げ

## [2.5.11] - 2026-07-21

### Changed
- 銘柄詳細の企業価値テーブルをスクロール枠に固定

### Removed
- 銘柄詳細の株価 OHLC テーブル

### Fixed
- 銘柄詳細のコーポレートアクション補正で、問い合わせが件数分発生していた問題（応答時間の改善）

## [2.5.10] - 2026-07-20

### Removed
- Slack 通知機能（システムイベントはダッシュボードで確認する）

### Fixed
- dev の H2 コンソールが 403 で開けない問題

## [2.5.9] - 2026-07-19

### Changed
- 株式総数の採用基準を、提出日現在の発行数を優先する方式に変更

## [2.5.8] - 2026-07-19

### Fixed
- 四半期純利益の科目名のバリエーションを取得できない問題（科目を追加し、科目名の照合で空白を正規化）

## [2.5.7] - 2026-07-19

### Fixed
- 当期純利益で、親会社株主に帰属する値を優先していなかった問題
- 株式総数の判定閾値の誤り

## [2.5.6] - 2026-07-19

### Fixed
- 株価取得が 403 で遮断される問題（User-Agent を設定）

## [2.5.5] - 2026-07-19

### Added
- 分析ランキングの鮮度フィルタと、株価の更新が止まっている銘柄を知らせるバナー

### Changed
- 株式総数の抽出を、表記の揺れに強い方式に変更

## [2.5.4] - 2026-07-19

### Fixed
- 評価処理の連鎖が止まったまま再開しない問題。株価取得バッチは、個社で例外が起きても残りの会社の処理を続ける

## [2.5.3] - 2026-07-18

### Added
- 会社一覧のメインフィルタを DB で管理し、画面から編集できる機能
- アプリアイコン（favicon / PWA）

### Changed
- 分析画面の分布・バックテストの集計を高速化

### Removed
- アプリケーション側の認証機構（**破壊的変更**。アクセス制御はネットワーク境界に委ねる）

### Fixed
- 本番の DB 接続にタイムアウトが設定されていなかった問題（`connectTimeout` / `socketTimeout` を設定）

## [2.5.2] - 2026-07-18

### Fixed
- 書類の期間の判定で、親書類の判定が誤っていた問題
- バックフィルが、1 日分の例外で全体を止めてしまう問題

## [2.5.1] - 2026-07-17

### Fixed
- 科目マスタの並び替えで発生する NullPointerException

## [2.5.0] - 2026-07-17

### Added
- 半期報告書（書類種別 160 / 170）の収集・分析・画面表示
- 銀行業・保険業の分析（純資産ベースの企業価値モデル）

## [2.4.0] - 2026-07-16

### Added
- 係数の一括再計算バッチと管理エンドポイント（`POST /v1/admin/analysis/recalculate`）

### Changed
- PER・PBR・グレアム指数などの投資指標を保存せず、財務諸表値と株価から表示時に計算する方式に変更

### Removed
- `analysis_result` の指標 4 列（BPS / EPS / ROE / ROA）

## [2.3.16] - 2026-07-16

### Fixed
- トラストヘッダーによる認証で、エラーページが空の 401 応答になる問題

## [2.3.15] - 2026-07-15

### Added
- 当期純利益の「親会社株主に帰属する」系の科目名のバリエーション

### Changed
- BPS / EPS / ROE / ROA を保存せず、財務諸表値から表示時に計算する方式に変更
- 本番の認証を、リバースプロキシの署名付きトラストヘッダーへ委譲

### Fixed
- 追加した科目の ID が、本番で手動追加した行と衝突する問題

## [2.3.14] - 2026-07-15

### Security
- 本番の DB 資格情報を `application-prod.yml` から環境変数へ外部化

## [2.3.13] - 2026-07-13

### Added
- 取得した財務値が前回値から大きく乖離したときの検証と警告通知
- 指標のバックフィル機構と管理エンドポイント

### Changed
- 業種別の営業利益係数を、東証 33 業種の PER をもとにした値へ更新

### Fixed
- 四半期の企業価値で、営業利益以外も年換算していた問題
- PER とグレアム指数を、負の値でも算出していた問題
- 財務値の検証で、符号が反転したときに比率の判定が誤る問題

## [2.3.12] - 2026-07-10

### Added
- 分析ダッシュボード（`/v3/analysis`）。個別銘柄の評価推移、評価精度のバックテスト、分布・業種比較

### Changed
- 株価取得と全件評価の操作を会社一覧へ移動
- スマホ画面の操作性を改善し、分析画面のテーブルをカード表示に変更

### Removed
- 株価評価画面（`/v3/valuation`）。分析ダッシュボードへ統合

### Fixed
- 分析ダッシュボードのテーブル見出しと会社名が、モバイルで 1 文字ずつ折り返される問題

## [2.3.11] - 2026-07-04

### Added
- 銘柄詳細の星マーク（注目）。お気に入りは画面遷移なしで切り替えられる

### Changed
- 会社一覧のバッジ表示を統合し、表示項目を拡張

### Fixed
- ログイン後の遷移先が一定しない問題（常に会社一覧へ遷移する）

## [2.3.10] - 2026-06-28

### Added
- 会社一覧の表示件数の切り替え（10 / 25 / 50 / 100）
- 会社一覧から画面遷移なしでお気に入り登録する機能

### Changed
- サマリーチャートの配色を、企業価値は緑・株価はグレーに変更
- バリュー値バッジの配色を、Good は青・Bad は赤に統一
- 会社一覧の行の展開を、既定で開いた状態に変更
- ページネーションを一覧の上下両方に配置

## [2.3.9] - 2026-06-27

### Changed
- 会社一覧のサマリーと銘柄詳細の表示を高速化

### Fixed
- 株価取得のスケジューラが起動時に失敗する問題
- グラフが高さ 0 で描画され、表示されない問題

## [2.3.8] - 2026-06-22

### Added
- 株式分割・併合を反映した株価の調整（有価証券報告書の基準に合わせる）
- 株価の取得元が停止したことの検知
- Prometheus のスクレイピング向けの HTTP Basic 認証

### Changed
- Yahoo Finance からの株価取得を無効化

## [2.3.7] - 2026-06-21

### Added
- ログイン画面へのアプリバージョン表示
- 銘柄詳細のバリュエーションサマリーカードと、各カードの折りたたみ
- 会社一覧の行展開と、展開部分のサマリーチャート

### Changed
- 会社一覧を 6 列 + 行展開の構成に変更
- 銘柄詳細の情報カードを 5 つに再編成し、サマリーグラフの株価を提出日基準の年次データに変更
- スマホの銘柄詳細で、底部ナビを前後の銘柄への移動に変更し、アクションボタンをヘッダーのメニューへ移動
- 会社一覧の取得・分析フォームを、ヘッダーのアクションメニューへ移動

### Security
- esbuild の脆弱性に対応する版へ更新

## [2.3.6] - 2026-06-21

### Fixed
- リバースプロキシ配下で、リダイレクト先とセッション Cookie の Secure 属性が正しく決まらない問題

## [2.3.5] - 2026-06-20

### Fixed
- HTTP で接続する環境でログインできない問題

## [2.3.4] - 2026-06-20

### Fixed
- ログイン後にルートパスへリダイレクトされ、エラーになる問題

### Security
- 本番設定に、リバースプロキシ・Actuator・Cookie のセキュリティ設定を追加
- URL へのセッション ID（`jsessionid`）の付与を無効化
- HSTS の `includeSubDomains` を無効に変更

## [2.3.3] - 2026-06-20

### Changed
- Basic 認証から Form Login に変更（モバイル対応）

### Fixed
- iPhone の Safari でログインボタンが反応しない問題

## [2.3.2] - 2026-06-20

### Added
- 外部公開向け Basic 認証・セキュリティ強化（Spring Security / CSP / HttpOnly Cookie / HSTS）
- デスクトップサイドバーの折りたたみ機能（`localStorage` で永続化）
- フッターへのアプリバージョン表示
- 残余利益モデル（RIM）の理論株価と2モデル合意度
- 企業価値算出係数の業種別重みづけ対応
- グレアム指数の業種内 z スコア表示
- 企業価値算出係数を `app.config.analysis` に外部化

## [2.3.1] - 2026-06-19

### Added
- 銘柄詳細への専門用語ツールチップ
- 銘柄詳細の提出日順前後ナビ（前の銘柄 / 次の銘柄ボタン）
- `/v3/index` デフォルトソートを `submitDate desc → code desc` に変更
- スマホ向け UI 刷新（3 タブボトムバー / テーブルカード化 / 並び替え select）
- PNG ビジュアルリグレッションテスト（5 画面 × 2 viewport = 10 ケース）

### Fixed
- `edinet-list-detail` で null 要素が `EL1007E` になる Thymeleaf バグ

## [2.3.0] - 2026-05-13

### Added
- 全画面を AdminLTE / jQuery / Bootstrap 4 から Tailwind CSS 3.4 / htmx 2.0 / Alpine.js 3 へ刷新
- ダークモード対応（`prefers-color-scheme` + localStorage トグル）
- Chart.js 4 による銘柄詳細グラフ（14 個）
- htmx 部分更新による高速テーブル検索・ソート・ページネーション
- Playwright スナップショット回帰検証

## [2.2.13] - 2024-03-10

### Changed
- EDINET API v2 対応

## [2.2.0] - 2022-12-10

### Added
- Graham 指数によるバリュエーション評価
- 株価評価画面（`/v3/valuation`）

## [2.1.0] - 2022-07-10

### Added
- 残余利益モデル（RIM）初期実装
- Resilience4j CircuitBreaker / RateLimiter によるスクレイピング保護

## [2.0.0] - 2022-04-01

### Changed
- クリーンアーキテクチャへのリアーキテクチャ（UseCase / Interactor 分離）
- Doma 2 + Flyway による永続化層の刷新

## [1.0.0] - 2020-07-18

### Added
- 初回リリース
- EDINET XBRL スクレイピング・企業価値算出・Web 画面表示の基本機能

[Unreleased]: https://github.com/dazoyee/fundanalyzer/compare/v2.6.2...HEAD
[2.6.2]: https://github.com/dazoyee/fundanalyzer/compare/v2.6.1...v2.6.2
[2.6.1]: https://github.com/dazoyee/fundanalyzer/compare/v2.6.0...v2.6.1
[2.6.0]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.22...v2.6.0
[2.5.22]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.21...v2.5.22
[2.5.21]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.20...v2.5.21
[2.5.20]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.19...v2.5.20
[2.5.19]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.18...v2.5.19
[2.5.18]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.17...v2.5.18
[2.5.17]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.16...v2.5.17
[2.5.16]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.15...v2.5.16
[2.5.15]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.14...v2.5.15
[2.5.14]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.13...v2.5.14
[2.5.13]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.12...v2.5.13
[2.5.12]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.11...v2.5.12
[2.5.11]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.10...v2.5.11
[2.5.10]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.9...v2.5.10
[2.5.9]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.8...v2.5.9
[2.5.8]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.7...v2.5.8
[2.5.7]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.6...v2.5.7
[2.5.6]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.5...v2.5.6
[2.5.5]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.4...v2.5.5
[2.5.4]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.3...v2.5.4
[2.5.3]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.2...v2.5.3
[2.5.2]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.1...v2.5.2
[2.5.1]: https://github.com/dazoyee/fundanalyzer/compare/v2.5.0...v2.5.1
[2.5.0]: https://github.com/dazoyee/fundanalyzer/compare/v2.4.0...v2.5.0
[2.4.0]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.16...v2.4.0
[2.3.16]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.15...v2.3.16
[2.3.15]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.14...v2.3.15
[2.3.14]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.13...v2.3.14
[2.3.13]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.12...v2.3.13
[2.3.12]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.11...v2.3.12
[2.3.11]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.10...v2.3.11
[2.3.10]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.9...v2.3.10
[2.3.9]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.8...v2.3.9
[2.3.8]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.7...v2.3.8
[2.3.7]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.6...v2.3.7
[2.3.6]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.5...v2.3.6
[2.3.5]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.4...v2.3.5
[2.3.4]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.3...v2.3.4
[2.3.3]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.1...v2.3.3
[2.3.1]: https://github.com/dazoyee/fundanalyzer/compare/v2.3.0...v2.3.1
[2.3.0]: https://github.com/dazoyee/fundanalyzer/compare/v2.2.13...v2.3.0
[2.2.13]: https://github.com/dazoyee/fundanalyzer/compare/v2.2.0...v2.2.13
[2.2.0]: https://github.com/dazoyee/fundanalyzer/compare/v2.1.0...v2.2.0
[2.1.0]: https://github.com/dazoyee/fundanalyzer/compare/v2.0.0...v2.1.0
[2.0.0]: https://github.com/dazoyee/fundanalyzer/compare/v1.0.0...v2.0.0
[1.0.0]: https://github.com/dazoyee/fundanalyzer/releases/tag/v1.0.0
