# fundanalyzer

EDINET から取得した有価証券報告書（XBRL）と各種株価サイトのスクレイピング結果を突き合わせ、企業価値（理論株価・割引率・バリュエーション指標）を算出して Web 画面で可視化する Spring Boot アプリケーション。

## 技術スタック

各ライブラリの版は [`pom.xml`](pom.xml) と [`src/main/frontend/package.json`](src/main/frontend/package.json) が定義元。

| カテゴリ | 採用技術 |
|---|---|
| バックエンド | Java / Spring Boot / Doma / Flyway |
| フロントエンド | Thymeleaf / Tailwind CSS / htmx / Alpine.js / Chart.js / lucide |
| データベース | MariaDB（本番） / H2（dev・test） |
| 可観測性 | log4j2 / Micrometer / Resilience4j |
| 外部連携 | EDINET API / 日経・kabuoji3・minkabu・Yahoo Finance |

## インストール

前提は JDK のみ（版は [`.java-version`](.java-version)）。
Maven は Maven Wrapper が、フロントエンドのビルドに使う Node はビルド時に `frontend-maven-plugin` が取得する。

```bash
git clone https://github.com/dazoyee/fundanalyzer.git
cd fundanalyzer
./mvnw clean package -DskipTests
```

## 使い方

`dev` プロファイル（既定）は H2 とテスト用データで起動する。画面を見るだけなら EDINET の API キーは要らない。

```bash
./mvnw spring-boot:run -Dspring-boot.run.jvmArguments='-Dspring.devtools.restart.enabled=false'
```

起動後、`http://localhost:8889/fundanalyzer/v3/index` を開く。

### 画面

URL はコンテキストパス `/fundanalyzer` からの相対パス。

| 画面 | URL |
|---|---|
| 銘柄一覧 | `/v3/index` |
| 銘柄詳細 | `/v3/corporate?code={code}` |
| 分析 | `/v3/analysis` |
| ダッシュボード | `/v3/dashboard` |
| EDINET 一覧 | `/v3/edinet-list` |
| EDINET 一覧（提出日別の詳細） | `/v3/edinet-list-detail?submitDate={yyyy-MM-dd}` |

## 設定

| プロファイル | アプリのポート | Actuator のポート | DB | スケジューラ |
|---|---|---|---|---|
| `dev`（既定） | 8889 | 8989 | H2 | 無効 |
| `prod` | 8890 | 8990 | MariaDB | 有効 |

- 設定ファイルは `src/main/resources/application.yml`（共通）と `application-dev.yml` / `application-prod.yml`（プロファイル個別）。
- 本番は Windows サービスとして [`release/start.bat`](release/start.bat) で起動する。EDINET の API キーと DB の資格情報は、[`release/env.example`](release/env.example) をコピーした `release/env` に設定する。リリースは GitHub Release の JAR を [`release/deploy.ps1`](release/deploy.ps1) で配置する（手順は [CONTRIBUTING.md](CONTRIBUTING.md) の「リリースフロー」）。

## ドキュメント

| ドキュメント | 場所 |
|---|---|
| 変更履歴 | [CHANGELOG.md](CHANGELOG.md) |
| セキュリティ方針・脆弱性報告 | [SECURITY.md](SECURITY.md) |
| 開発ガイドライン | [`docs/guideline/`](docs/guideline/README.md) |
| タスク記録・設計メモ | [`docs/notes/`](docs/notes/) |
| ADR（アーキテクチャ決定記録） | [`docs/adr/`](docs/adr/) |
| ER 図・構成図 | [`develop/document/`](develop/document/) |

## 貢献

開発環境の構築・ビルド・テスト・コミット規約は [CONTRIBUTING.md](CONTRIBUTING.md) を参照。
