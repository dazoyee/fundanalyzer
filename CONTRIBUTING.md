# Contributing Guide

開発・ビルド・コミットに関する規約をまとめます。
詳細な手順は [`docs/guideline/`](docs/guideline/README.md) を一次情報源として参照してください。

---

## ブランチ戦略

[Git Flow](https://nvie.com/posts/a-successful-git-branching-model/) を採用しています。

| ブランチ | 役割 |
|---|---|
| `main` | 常時リリース可能。直接 push 禁止 |
| `develop` | 開発の統合ブランチ。作業ブランチのベース |
| `feature/*` `fix/*` 等 | 短命の作業ブランチ。`develop` から派生し `develop` にマージ |
| `release/vX.Y.Z` | リリース準備ブランチ。`develop` から作成し `main` にマージ |

### ブランチ命名規約

```
<種別>/<簡潔な内容>
```

| 種別 | 用途 |
|---|---|
| `feature` | 新機能追加 |
| `fix` | バグ修正 |
| `refactor` | 挙動を変えないリファクタリング |
| `docs` | ドキュメントのみの変更 |
| `test` | テスト追加・修正のみ |
| `chore` | ビルド・依存更新など |

---

## コミット規約

[Conventional Commits](https://www.conventionalcommits.org/ja/v1.0.0/) に従います。

```
<type>: <要約（50文字以内）>

<本文：なぜ変更したかを書く>

<フッタ：関連タスク番号・Co-Authored-By 等>
```

- 本文には **「なぜ」** を書く（「何を」は diff で読める）
- 要約の末尾にピリオドを付けない
- 1 タスク = 1 コミット（主ブランチへは Squash Merge で取り込む）

### 禁止事項

- `main` への直接 push・強制 push
- `--no-verify` によるフックのスキップ
- シークレット（API キー・パスワード）のコミット
- 公開済みコミットの `--amend`

---

## 開発フロー

タスクは以下の 5 ステップで進めます。詳細は [`docs/guideline/workflow.md`](docs/guideline/workflow.md) を参照。

1. **把握・整理** — 関連コード・ドキュメントを確認し、スコープを確定する
2. **プロトタイピング** — API・ER 図・シーケンス図などで外から見える形を作る
3. **設計（影響設計＋テスト設計）** *(Gate 1: 人間承認必須)* — 影響範囲分析・設計ドキュメント更新・テスト戦略とテストケースの作成
4. **実行サイクル** — テストファーストで実装する
5. **実装作業後の検証** *(Gate 2: 人間承認必須)* — CI 通過・コードレビュー・動作確認

Gate 1 / Gate 2 は人間レビュアの承認が必須です（スキップ不可）。

---

## リリースフロー

### 自動リリースパイプライン（推奨）

`.github/workflows/pipeline.yml` の `Pipeline` ワークフローが、リリースブランチ作成から
本番デプロイ・`develop` へのバックマージまでを自動実行する。トリガーは `workflow_dispatch` で、
`version` 入力を空にすると CI（Temurin 25 の `windows-latest` で `./mvnw clean test -DexcludedGroups=playwright`）、バージョンを指定するとリリース＋本番デプロイが走る。

```bash
# CIのみ実行（テスト）
gh workflow run pipeline.yml --repo dazoyee/fundanalyzer

# リリース＋本番デプロイを実行（例: 2.5.11）
gh workflow run pipeline.yml -f version=2.5.11 --repo dazoyee/fundanalyzer
```

リリースジョブ（`release`）は本番ホスト上の self-hosted runner（ラベル: `fundanalyzer`）で動作し、
以下を順に行う。

1. `origin/develop` から `release/vX.Y.Z` を作成し、SNAPSHOT を外してリリースコミット
2. `main` へ `--no-ff` マージし、タグ `vX.Y.Z` を付けて `origin` へ push
3. `mvnw.cmd clean package -DskipTests` でビルド
4. Windows サービス（`fundanalyzer`）を停止し、現行 JAR をバックアップした上で新 JAR に差し替えて起動
5. Actuator ヘルスチェック（`http://localhost:8990/actuator/health`）に成功するまでリトライし、
   失敗時はバックアップ JAR へ自動ロールバックしてジョブを失敗させる
6. ヘルスチェック成功時のみ、リリースブランチを `develop` へバックマージし、次期 `SNAPSHOT` バージョンを
   コミットして `origin/develop` へ push する

このため、手元での `git checkout`/`merge`/`tag`/SSH デプロイ操作は本来不要であり、
下記「手動リリース手順」は自動パイプラインが使えない場合の参考手順として残す。

### 手動リリース手順（参考）

Git Flow 標準の手順でリリースする場合の操作は以下の通り。

#### 1. リリースブランチを作成

```bash
git checkout develop
git checkout -b release/vX.Y.Z
```

#### 2. pom.xml のバージョンを更新（SNAPSHOT を外す）

```bash
./mvnw versions:set -DnewVersion=X.Y.Z
./mvnw versions:commit
```

#### 3. リリースコミット

```bash
git commit -am "release: vX.Y.Z"
```

#### 4. main にマージ＋タグ付け

```bash
git checkout main
git merge --no-ff release/vX.Y.Z
git tag vX.Y.Z
git push origin main --tags
```

#### 5. develop にバックマージ

```bash
git checkout develop
git merge --no-ff release/vX.Y.Z
```

#### 6. 次バージョンの SNAPSHOT を develop にコミット

```bash
./mvnw versions:set -DnewVersion=X.Y.(Z+1)-SNAPSHOT
./mvnw versions:commit
git commit -am "chore: prepare next development version X.Y.(Z+1)-SNAPSHOT"
git push origin develop
```

#### 7. リリースブランチを削除

```bash
git branch -d release/vX.Y.Z
```

---

## 依存関係の更新（Dependabot）

`.github/dependabot.yml` で、Maven（`/`）・npm（`/src/main/frontend`）・GitHub Actions（`/`）の更新 PR を作る。
設定ファイルは既定ブランチ（`main`）にあるものが読まれるため、`develop` への追加はリリースで `main` に届いた後に有効になる。

- **バージョン更新**: `target-branch: develop` で `develop` 向けに作られる。コミットの接頭辞は `build(deps)`（Actions は `ci(deps)`）、ラベルは `dependencies`。Maven・npm は minor・patch を 1 本の PR にまとめ、major は個別の PR になる。
- **Spring Boot**: `org.springframework.boot:*` は minor・major の更新を無視し、patch のみ受ける。minor 以上は別の移行作業として扱う。
- **セキュリティ更新**: `target-branch` を指定していても、セキュリティ更新の PR は `main` 向けに作られる。`main` へはマージせず、同じ更新を `develop` に取り込む（`develop` から作業ブランチを切って該当の更新を `git cherry-pick` し、`develop` 向けの PR にする）。取り込んだ後、`main` 向けの PR はクローズする（`main` には次のリリースで届く）。
- **CI**: `pipeline.yml` は `workflow_dispatch` のみで、PR では自動実行されない。マージ前に、PR のブランチを指定して「CI のみ」を手動で実行する（`gh workflow run pipeline.yml --ref <dependabot のブランチ名> --repo dazoyee/fundanalyzer`、`version` は空）。
- **フロントエンドの更新**: Playwright テストは CI から除外されているため、CI の成功では見た目の崩れを検知できない。npm の更新 PR は、マージ前にローカルで次を実行し、基準画像との差が無いことを確かめる。

  ```bash
  ./mvnw test -Dtest='MobileScreenshotRegressionTest,ComputedStyleRegressionTest,Phase8ScreenSnapshotTest' -DexcludedGroups=
  ```

### 設定の有効化時に残っている `dependabot/*` ブランチの整理

`develop` 向けの設定が有効になる前に作られた `dependabot/*` ブランチ（と PR）は、向き先が `main` のものがあり、`develop` に取り込めない。次の手順で整理する。ブランチの削除には権限が要るため、承認者の指示で行う。

1. `git branch -r --list 'origin/dependabot/*'` と `gh pr list --search 'head:dependabot/' --state open` で、残っているブランチと PR を確かめる。
2. PR があればクローズし、ブランチを削除する（`gh pr close <番号> --delete-branch`、PR が無いものは `git push origin --delete <ブランチ名>`）。
3. 次回の Dependabot の実行で、`develop` 向けに更新 PR が作り直される。取り込みたい更新が既にあるときは、クローズする前に内容を確かめ、必要なら `develop` へ取り込む。

---

## ビルド・テスト

Maven Wrapper を使用します（`mvn` コマンドは使用しない）。

JDK 25 が必要です（Mac の Homebrew なら `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home`）。
スクリーンショット回帰テスト（`MobileScreenshotRegressionTest`、playwright グループ）の基準画像は撮影した macOS の Chromium でのみ一致します。別の OS では撮り直してください（手順はテストクラスの Javadoc）。

```bash
# クリーンビルド
./mvnw clean package

# テスト実行（Playwright 除外）
./mvnw test -DexcludedGroups=playwright

# 静的解析一式（CI には含まれないためローカルで実行する）
./mvnw test surefire-report:report pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs
./mvnw checkstyle:check
```

---

## 空の DB からの構築と検証

本番（MariaDB 10.7.3）のスキーマは `V0.1.0__init_create.sql` の定義とは一致しない（例: `industry.id` は `INT`、`V0.1.0` は `BIGINT UNSIGNED`）。
`V0.1.0` は `company.industry_id`（`INT(10)`）と `industry.id`（`BIGINT UNSIGNED`）の型が違うため、空の MariaDB に流すと外部キーのエラー（Error 1005）で失敗する。
そのため、空のスキーマには本番のスキーマ定義と同じ内容の baseline migration（Flyway の B 接頭辞）を適用する。

- 置き場所: `src/main/resources/db/baseline/B0.4.8__baseline.sql`。`db/migration` の下には置かない（dev の `locations` は `db/migration` を再帰的に読むため）。
- 有効にする場所: `application-prod.yml` の `spring.flyway.locations`（`classpath:db/migration,classpath:db/baseline`）だけ。dev・test（H2）は読まない。
- 動作: 履歴表の無い空のスキーマでは B だけが適用され（`V0.4.8` 以前の `V` は適用されない）、履歴のある DB では B は無視される。本番の履歴・チェックサムは変わらない。
- 内容: 全表の定義（表・列・インデックス・外部キー・CHECK・文字コード）と、マスタの初期データ。マスタ（`industry`・`bs_subject`・`pl_subject`・`scraping_keyword`）は本番の行を `id` ごと含み、`view_filter_setting` は利用者が画面から変える設定値のため本番の値ではなく `V` 由来の既定値を含む。
- 版の扱い: B は `B0.4.8` で固定する。以降のスキーマ変更は従来どおり `V0.4.9` 以降を追加する。B を作り直すのは、古い `V` を畳みたいときだけにする。
- 対象: MariaDB のみ。マイグレーションは `ALTER TABLE IF EXISTS` などの MariaDB 前提の構文を使うため、MySQL 8 は対象外とする。
- 構築後の状態: 上記 5 表に行があり、それ以外の表は空である。`company`（企業の一覧）・`document`・`edinet_document`・財務諸表・株価・分析結果などは空のため、運用に入るには企業一覧の取り込み（EDINET からの CSV 取り込み。スケジューラの `company` ジョブ）、以降の書類・株価の取り込みを実行する。`industry` に入る業種は、企業の取り込みが参照する。

### 空の DB から構築する

使い捨ての MariaDB を Docker で起動し、`prod` プロファイルでアプリを起動すると、Flyway が B を適用する。
資格情報はその場で生成し、ファイルや文書に残さない。ポートは 3306 を避ける。

```bash
PW="$(openssl rand -hex 8)"
docker run -d --name fa-baseline-check -e MARIADB_ROOT_PASSWORD="$PW" -p 127.0.0.1:33306:3306 mariadb:10.7.3
docker exec -e MYSQL_PWD="$PW" fa-baseline-check mariadb -uroot -e 'CREATE DATABASE fundanalyzer'
```

`application-prod.yml` は接続先を `localhost:3306` に固定しているため、環境変数で上書きする。
`prod` ではスケジューラが動き外部サイトへ通信するため、`rest-client` の `base-uri` をすべて到達できないアドレスに上書きし、起動を確かめたらすぐ止める。
ポートは本番の 8890 / 8990 を避ける。

```bash
URL='jdbc:mysql://127.0.0.1:33306/fundanalyzer?serverTimezone=Asia/Tokyo'
DEAD=http://127.0.0.1:9
SPRING_PROFILES_ACTIVE=prod DB_USERNAME=root DB_PASSWORD="$PW" \
SPRING_DATASOURCE_URL="$URL" SPRING_FLYWAY_URL="$URL" \
java -jar target/fundanalyzer-*.jar --server.port=18890 --management.server.port=18990 \
  --app.config.rest-client.edinet.base-uri=$DEAD --app.config.rest-client.edinet-codelist.base-uri=$DEAD \
  --app.config.rest-client.nikkei.base-uri=$DEAD --app.config.rest-client.kabuoji3.base-uri=$DEAD \
  --app.config.rest-client.minkabu.base-uri=$DEAD --app.config.rest-client.yahoo-finance.base-uri=$DEAD
```

ログに `Migrating schema ... to version "0.4.8 - baseline"` と `Successfully applied 1 migration` が出れば B が適用されている。
終わったら `docker rm -f fa-baseline-check` で片付ける。

### 検証（B を作り直したとき、Flyway を更新したとき）

次の 3 点を満たすことを確かめる。

1. 空の DB: B だけが適用され（`flyway_schema_history` は `B0.4.8` の 1 行）、できたスキーマが本番のスキーマ定義と一致する。
2. 本番相当の DB（本番の表定義と `flyway_schema_history` を再現したもの）: `migrate` が何も適用せず、履歴とスキーマが前後で変わらない。`validate` のチェックサム検証が通る。
3. dev・test: `./mvnw test -DexcludedGroups=playwright` が通る。

スキーマの比較は、両方を同じ手順で出力して差分を取る。`flyway_schema_history` と `AUTO_INCREMENT` の値は比較から外す。

```bash
docker exec -e MYSQL_PWD="$PW" fa-baseline-check mariadb-dump -uroot --default-character-set=utf8mb4 \
  --no-data --skip-comments --compact --skip-triggers --ignore-table=fundanalyzer.flyway_schema_history fundanalyzer \
  | sed -E 's/ AUTO_INCREMENT=[0-9]+//' | grep -v '^/\*!40101 SET' > actual.sql
```

本番の表定義は、読み取りだけで `mariadb-dump --no-data` を取得して同じ正規化をかけ、`CREATE TABLE` 部分を比べる（データ行と資格情報は取得しない）。

### B の作り直し

B は「本番のスキーマ定義」「本番のマスタ行」「`V` 由来の `view_filter_setting` の既定値」から作る。

1. 本番の表定義（`mariadb-dump --no-data`）と、マスタ 4 表の行（`mariadb-dump --no-create-info --complete-insert --skip-extended-insert --default-character-set=utf8mb4 <DB> industry bs_subject pl_subject scraping_keyword`）を、読み取りだけで取得する。取得した行に個人情報・資格情報・環境固有のパスなど、マスタとして不自然なものが無いことを目で確かめる。表定義を使い捨ての MariaDB の空 DB に流す（スキーマ源）。
2. `V0.1.0` の `company.industry_id` だけを `BIGINT UNSIGNED` に直した一時ファイル（リポジトリのファイルは変えない）を別の空 DB に流し、`prod` 相当の設定（`baseline-on-migrate: true`、`baseline-version: 0.1.0`、`locations` は `classpath:db/migration` のみ）でアプリまたは Flyway を実行して、`V0.1.1` 以降を適用する（`view_filter_setting` の既定値の取得元）。マスタに `V` 由来の行が含まれていることは、`id` ではなく内容（`outline_subject_id`・`detail_subject_id`・`name`、`keyword` など）で突き合わせて確かめる（`id` は本番と `V` 由来で異なる）。
3. スキーマ源から `mariadb-dump --no-data --skip-comments --compact --skip-triggers --ignore-table=<DB>.flyway_schema_history` で `CREATE TABLE` を出力し、`AUTO_INCREMENT=n` と `/*!40101 SET ...*/` の行を除く。
4. マスタ 4 表は、取得した `INSERT` 行をそのまま使う（`id` と `created_at` は本番の値）。`view_filter_setting` は `V` 由来の DB から `mariadb-dump --skip-comments --compact --no-create-info --skip-extended-insert --complete-insert` で出力し、生成時刻を埋め込まないよう `updated_at` を除く（既定値に任せる）。
5. 先頭に説明コメントと `SET FOREIGN_KEY_CHECKS = 0;`、末尾に `SET FOREIGN_KEY_CHECKS = 1;` を付けて `B<最新の V の版>__baseline.sql` とする。表の出力順は外部キー先が後になりうるため、この間は外部キーの検査を止める。
6. 上の「検証」を行う。加えて、空の DB に適用した後のマスタ 4 表が取得した行と一致すること、各表の `AUTO_INCREMENT` の次の値が最大 `id` より大きいこと（1 行 `INSERT` して衝突しないこと）を確かめる。

---

## コーディング規約

- Java 25 / Spring Boot 4.1.3
- 値クラス・エンティティは `record` で書く（Lombok は可変クラスなど既存の一部のみ）
- `logging.level.org.apache.hc` を DEBUG 以下にしない（EDINET の API キーを含む URL がログに出る）
- Checkstyle: `sun_checks.xml`（`./mvnw checkstyle:check` で確認）
- パッケージ構成: 機能別（`user/`, `order/` 等）。タイプ別（`controller/`, `service/`）は禁止
- クリーンアーキテクチャの依存方向を崩さない（`web` → `usecase` → `interactor` → `service/dao`）
- 新しい処理を追加する場合は `XxxUseCase`（interface）と `XxxInteractor`（impl）の対で追加

詳細は [`CLAUDE.md`](CLAUDE.md) のコーディング規約を参照してください。
