# Changelog

このプロジェクトのすべての注目すべき変更を記録します。
フォーマットは [Keep a Changelog](https://keepachangelog.com/ja/1.0.0/) に準拠し、
バージョン管理は [Semantic Versioning](https://semver.org/lang/ja/) に従います。

---

## [Unreleased]

## [2.6.1] - 2026-11-30

### Added
- 空の MariaDB から構築するための初期スキーマ（Flyway の baseline migration `B0.4.8`）。本番用の `locations` にだけ追加し、履歴のある DB では適用されない。業種・科目・スクレイピングのキーワードのマスタを含む
- zip 展開の上限（展開後の総サイズ 500MB、エントリ数 10,000。`app.config.scraping.decode-limit.*` で変更できる）
- ダウンロード済みで未解凍の書類を、次回の処理で再解凍する経路
- Dependabot の設定（Maven・npm・GitHub Actions。バージョン更新の向き先は develop）

### Changed
- Tailwind CSS 3 系の見た目を保つ互換設定を外し、Tailwind 4 の既定値へ移行。配色がわずかに変わり、一部の画面で行の高さと余白が変わる。影と角丸、ボタンのカーソルは従来どおり
- 書類のダウンロードと解凍を一時ファイル経由に変更。通信の途中切断などの一時的な失敗は、エラーで固定せず次回の処理で再試行する
- 企業一覧・書類一覧・分布の集計で、業種マスタを 1 回だけ読むように変更（画面の応答時間の改善）
- release ジョブの `actions/checkout` を v7 へ更新
- dev の表示期間の設定を広げ、seed の日付が古くなっても画面にデータが表示されるように変更

### Fixed
- 書類のダウンロードが途中で切れたとき、欠けた zip が取得済みとして扱われる問題
- 画面回帰テストの表示期間の指定が効いておらず、日付の経過で失敗する問題
- `CONTRIBUTING.md` の開発フローの記述（5 ステップ・Gate 1 / Gate 2）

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
- CI を Java 25 へ変更
- スクリーンショット回帰テストの対象を 5 画面 × desktop・mobile × light・dark に拡大

### Removed
- Jenkins 用のパイプライン定義とリリーススクリプト
- 未使用のトレーシング依存（OpenTelemetry / Zipkin）と Spring Cloud の BOM
- `release/start.bat` と `release/env.example` の Elastic APM エージェントの指定
- clover によるカバレッジ計測（JaCoCo に一本化）

### Security
- Apache HttpClient のログを warn に固定（DEBUG では EDINET の API キーを含む URL が出力されるため）

## [2.3.2] - 2026-06-20

### Added
- 外部公開向け Basic 認証・セキュリティ強化（Spring Security / CSP / HttpOnly Cookie / HSTS）
- デスクトップサイドバーの折りたたみ機能（`localStorage` で永続化）
- フッターへのアプリバージョン表示

### Changed
- Basic 認証から Form Login に変更（モバイル対応）

### Added（v2.3.1 から取り込み）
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

[Unreleased]: https://github.com/ioridazo/fundanalyzer/compare/v2.3.2...HEAD
[2.3.2]: https://github.com/ioridazo/fundanalyzer/compare/v2.3.1...v2.3.2
[2.3.1]: https://github.com/ioridazo/fundanalyzer/compare/v2.3.0...v2.3.1
[2.3.0]: https://github.com/ioridazo/fundanalyzer/compare/v2.2.13...v2.3.0
[2.2.13]: https://github.com/ioridazo/fundanalyzer/compare/v2.2.0...v2.2.13
[2.2.0]: https://github.com/ioridazo/fundanalyzer/compare/v2.1.0...v2.2.0
[2.1.0]: https://github.com/ioridazo/fundanalyzer/compare/v2.0.0...v2.1.0
[2.0.0]: https://github.com/ioridazo/fundanalyzer/compare/v1.0.0...v2.0.0
[1.0.0]: https://github.com/ioridazo/fundanalyzer/releases/tag/v1.0.0
