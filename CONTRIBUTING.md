# Contributing Guide

開発環境の構築・ビルド・テスト・コミットとリリースの規約をまとめます。
開発プロセス（タスクサイクル・Gate）の詳細は [`docs/guideline/`](docs/guideline/README.md) を一次情報源として参照してください。
脆弱性の報告は [SECURITY.md](SECURITY.md) の窓口へお願いします。

---

## 開発環境の構築

前提ツールは JDK のみです（版は [`.java-version`](.java-version) と `pom.xml` の `java.version`）。
Maven は Maven Wrapper を使います（`mvn` ではなく `./mvnw`）。
フロントエンドのビルドに使う Node は、ビルド時に `frontend-maven-plugin` が取得します（版は `pom.xml` の `node.version`）。

Mac の Homebrew で入れた JDK を使う場合は、`JAVA_HOME` を設定します（`<版>` は `.java-version` の値）。

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@<版>/libexec/openjdk.jdk/Contents/Home
```

IDE では注釈処理（annotation processing）を有効にします。
Doma の DAO 実装クラスはアノテーションプロセッサ（`doma-processor`）が生成するため、無効のままだとビルドが通りません。

### dev で起動する

```bash
./mvnw spring-boot:run -Dspring-boot.run.jvmArguments='-Dspring.devtools.restart.enabled=false'
```

- 画面: `http://localhost:8889/fundanalyzer/v3/index`
- Actuator: `http://localhost:8989/actuator/*`

スケジューラは `prod` プロファイルでのみ起動します。画面の確認だけなら EDINET の API キーは不要です。
ポートとプロファイルの対応は [README.md](README.md) の「設定」を参照してください。

### フロントエンドのウォッチモード

CSS・JS を編集するときは、別のターミナルで並行して起動します。

```bash
cd src/main/frontend
npm run watch:css
npm run watch:js
```

---

## ビルド・テスト・静的解析

```bash
# クリーンビルド（テスト込み）
./mvnw clean package

# テスト（Playwright 除外。CI と同じ）
./mvnw test -DexcludedGroups=playwright

# 単一テストクラス / 単一メソッド（@Nested のクラスは $ でつなぐ）
./mvnw test -Dtest=AnalyzeInteractorTest
./mvnw test -Dtest='AnalyzeInteractorTest$calculateCorporateValue#averageCorporateValue_allYear_isEmpty'

# 静的解析・カバレッジ一式
./mvnw test surefire-report:report pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs
./mvnw checkstyle:check
```

- CI（`.github/workflows/pipeline.yml` の `ci` ジョブ）が実行するのは `clean test -DexcludedGroups=playwright` だけです。静的解析と Playwright テストは CI に含まれないため、ローカルで実行します。
- `./mvnw checkstyle:check` は既存コードの指摘で失敗します。変更したファイルの指摘を増やさないことを基準にします。
- スクリーンショット回帰テスト（`MobileScreenshotRegressionTest`、playwright グループ）の基準画像は、撮影した macOS の Chromium でのみ一致します。別の OS では撮り直してください（手順はテストクラスの Javadoc）。

---

## コーディング規約

- Checkstyle の設定は `sun_checks.xml`（`./mvnw checkstyle:check` で確認）。
- 値クラス・エンティティは `record` で書く（Lombok は可変クラスなど既存の一部のみで、新規の値クラスには使わない）。
- パッケージは層で分ける（`client` / `config` / `domain` / `web` / `exception`）。依存方向は `web` → `domain.usecase` → `domain.interactor` → `domain.service` / `specification` → `dao` / `client` とし、Controller・Presenter・Scheduler から DAO や client を直接呼ばない。
- ユースケースは `XxxUseCase`（interface）と `XxxInteractor`（impl）の対で追加する。
- マイグレーションは既存の `V*.sql` を編集せず、新しい版を追加する。
- `logging.level.org.apache.hc` を DEBUG 以下にしない（EDINET の API キーを含む URL がログに出る）。
- `release/start.bat` は CP932 + CRLF で保存する。
- アーキテクチャを変えたときは `develop/document/*.drawio`（ER 図・フローチャート・構成図）を更新する。

---

## ブランチ戦略

[GitHub Flow](https://docs.github.com/ja/get-started/using-github/github-flow) を採用しています。ブランチは `main` と短命の作業ブランチだけです。

| ブランチ | 役割 |
|---|---|
| `main` | 唯一の長命ブランチ。作業ブランチのベースかつマージ先。直接 push 禁止（リリース処理も `main` へは push しない）。`pom.xml` は常に `SNAPSHOT` 版 |
| `feature/*` `fix/*` 等 | 短命の作業ブランチ。`main` から派生し、レビュー後に `main` へマージして削除する |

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
<type>(<scope>): <要約（50文字以内）>

<本文：なぜ変更したかを書く>

<フッタ：関連タスク番号・Co-Authored-By 等>
```

- 本文には **「なぜ」** を書く（「何を」は diff で読める）
- 要約の末尾にピリオドを付けない
- `<scope>` は変更箇所を表す任意の語（例: `feat(file):`、`docs(notes):`）。省略してよい
- `<type>` はブランチ命名規約の種別に加え、`build`・`ci` を使う
- 作業ブランチには意味のある単位で複数のコミットを積んでよい。`main` へは Merge Commit（`git merge --no-ff`）で取り込み、作業ブランチの履歴を残す（[`docs/guideline/git-strategy.md`](docs/guideline/git-strategy.md) の「マージ戦略」）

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

## 依存関係の更新（Dependabot）

`.github/dependabot.yml` で、Maven（`/`）・npm（`/src/main/frontend`）・GitHub Actions（`/`）の更新 PR を作る。
設定ファイルは既定ブランチ（`main`）のものが読まれる。

- **バージョン更新**: 既定ブランチ（`main`）向けに作られる。コミットの接頭辞は `build(deps)`（Actions は `ci(deps)`）、ラベルは `dependencies`。Maven・npm は minor・patch を 1 本の PR にまとめ、major は個別の PR になる。
- **Spring Boot**: `org.springframework.boot:*` は minor・major の更新を無視し、patch のみ受ける。minor 以上は別の移行作業として扱う。
- **セキュリティ更新**: バージョン更新と同じく `main` 向けに作られる。
- **CI**: `main` 向けの PR では `ci` ジョブが自動で動く（PR を更新すると古い実行は取り消される）。Dependabot の PR も同じで、マージ前に結果を確かめる。
- **フロントエンドの更新**: Playwright テストは CI から除外されているため、CI の成功では見た目の崩れを検知できない。npm の更新 PR は、マージ前にローカルで次を実行し、基準画像との差が無いことを確かめる。

  ```bash
  ./mvnw test -Dtest='MobileScreenshotRegressionTest,ComputedStyleRegressionTest,Phase8ScreenSnapshotTest' -DexcludedGroups=
  ```

---

## リリースフロー

### 全体の流れ

リリースは「GitHub Release を作る」と「本番へ配置する」の 2 段階に分かれる。本番ホストは GitHub の runner を持たず、
外部から本番ホストの処理を起動する経路は無い。

| 段階 | 実行場所 | 内容 |
|---|---|---|
| 1. Release の作成 | GitHub ホストの runner（`pipeline.yml` の `release` ジョブ） | `main` の HEAD から、テスト込みでビルドし、タグ `vX.Y.Z` と GitHub Release（JAR と SHA-256）を作る |
| 2. 本番への配置 | 本番ホスト（管理者の PowerShell で手動） | `release/deploy.ps1 -Version X.Y.Z` が Release から JAR を取得して差し替える |

### 1. Release の作成（`pipeline.yml`）

`.github/workflows/pipeline.yml` の `Pipeline` ワークフローのトリガーは次のとおり。

| トリガー | 動くジョブ |
|---|---|
| `main` 向けの PR（作成・更新） | `ci`（`windows-latest` で `clean test -DexcludedGroups=playwright`） |
| `workflow_dispatch`（`version` が空） | `ci` |
| `workflow_dispatch`（`version` を指定） | `release` |

```bash
# CIのみ実行（テスト）
gh workflow run pipeline.yml --repo dazoyee/fundanalyzer

# Release を作成（X.Y.Z はリリースする版）
gh workflow run pipeline.yml -f version=X.Y.Z --repo dazoyee/fundanalyzer
```

`release` ジョブは GitHub ホストの runner で、次を順に行う。`contents: write` の権限はこのジョブだけに付く。

1. `main` の HEAD を取得する（手動実行で選んだブランチには関係しない）
2. runner の中の `pom.xml` にだけ版 `X.Y.Z` を書き込む（コミットしない）
3. `mvnw.cmd clean package -DexcludedGroups=playwright` でテスト込みのビルドをする
4. ビルドしたコミットにタグ `vX.Y.Z` を付けて push する。`main` には push しない
5. GitHub Release を作り、`fundanalyzer-X.Y.Z.jar` と `fundanalyzer-X.Y.Z.jar.sha256` を添付する

- `main` の `pom.xml` は `SNAPSHOT` のまま変わらない。リリース時に指定した版が、JAR とタグ名に入る。
  タグは `SNAPSHOT` の `pom.xml` を持つコミットを指すため、タグのソースを手元でビルドするときは版を指定する（`./mvnw versions:set -DnewVersion=X.Y.Z`）。
- 失敗したリリースは、タグを付ける前なら `origin` に何も残らず、同じ版でそのまま再実行できる。
- Release の作成だけが失敗した場合は、同じ版で再実行すると、タグを作り直さずに Release の作成から再開する。
  再開できるのは、タグが今の `main` の HEAD と同じコミットにあり、Release に添付が無いときだけ。
  `main` が進んだ後、タグが別のコミットにある場合や、Release に添付が既にある場合は中止する（公開済みの添付は上書きしない）。
  この場合は、Release が無ければタグを削除して再実行するか、新しい版で出し直す。

### 2. 本番への配置（`release/deploy.ps1`）

本番ホストの管理者の PowerShell で、リポジトリを同じ版の状態にして実行する。

```powershell
.\release\deploy.ps1 -Version X.Y.Z
```

1. 管理者であること、サービス `fundanalyzer` が `Running` であること、版の形式を確かめる
2. 公開の GitHub Release から JAR と SHA-256 を、認証なしの HTTPS で取得する。取得先は Administrators と SYSTEM だけが書けるフォルダ
3. SHA-256 を照合する。これは「ダウンロードの破損の確認」であり、改ざんの防止ではない（JAR と SHA-256 は同じ Release から取るため）。一致しなければ何も変えずに中止する
4. サービスを停止し（停止中が終わるまで待つ）、`C:\apps\fundanalyzer\bin\fundanalyzer.jar` を `fundanalyzer.jar.bak` へ退避して差し替え、起動する
5. `http://localhost:8990/actuator/health` が 200 を返すまで待つ

- 停止した後のどの段階で失敗しても、元の JAR に戻して起動し、ヘルスチェックを確かめて、失敗として終わる（終了コード 1）。元の状態への復旧も確認できなかった場合は終了コード 2（手動対応）。
- 配置に失敗した版は欠番とする。原因を直してから、次の版で Release を作り直す。
- `start.bat` と `env` は変更しない。リポジトリの `release/start.bat` と本番の `start.bat` の内容が違うときは、警告だけが出る。起動引数や JVM オプションを変えたときは、`release/start.bat` を本番の `C:\apps\fundanalyzer\bin\start.bat` へ手動で配置する（サービスの停止と起動が要る。本番の `bin\env` は配置しない）。
- ログは `C:\apps\fundanalyzer\logs\deploy-<日時>.log` に残る。

### 手動で Release を作る場合（参考）

`pipeline.yml` が使えないときは、同じ内容を手元で行う。

```bash
git checkout main && git pull --ff-only
./mvnw versions:set -DnewVersion=X.Y.Z
./mvnw clean package -DexcludedGroups=playwright
git checkout -- pom.xml     # 版の書き換えはコミットしない
git tag vX.Y.Z
git push origin vX.Y.Z
sha256sum target/fundanalyzer-X.Y.Z.jar > target/fundanalyzer-X.Y.Z.jar.sha256   # 形式は「ハッシュ  ファイル名」
gh release create vX.Y.Z target/fundanalyzer-X.Y.Z.jar target/fundanalyzer-X.Y.Z.jar.sha256 --verify-tag --title vX.Y.Z --generate-notes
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
