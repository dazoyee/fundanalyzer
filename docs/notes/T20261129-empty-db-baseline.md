# T20261129 — 空の MariaDB への Flyway 適用失敗の対処（B 接頭辞の baseline migration）

## タスク要約（1 行）
`V0.1.0__init_create.sql` の外部キーの型不一致で空の MariaDB に Flyway が通らない問題を、Flyway の baseline migration（B 接頭辞）を本番用の `locations` にだけ追加して解消する（既存の V ファイルは編集しない。本番の履歴・チェックサムは変えない）。

## Gate 進捗 早見表
| Gate | 状態 | 承認者 | 回答日 |
|---|---|---|---|
| Gate 1: 設計の承認 | 合格 | iori-oiso | 2026-11-29 |
| Gate 2: 最終確認   | 合格 | iori-oiso | 2026-11-29 |

## 影響範囲タイプ 早見
- 参照層: 該当なし（Java のシンボル・SQL の列名は変えない。追加するのは SQL ファイル 1 本と `application-prod.yml` の `locations` の値のみ）
- 状態層: 該当なし（ステータス値・遷移ルールは変えない）
- データ層: 該当（既存の本番データは変えない。ただし新規ファイルの中身が本番の実スキーマと一致する必要があり、スキーマ定義の一致確認が要る。3.2・3.3）
- インフラ影響: C（データストア・スキーマ移行）、I（デプロイ・リリース）、J（互換性・依存関係）が該当。他は該当なし（3.4）

## 関連
- 着手日: 2026-11-29 / 完了日: - / 担当: AI エージェント（計画・試作・実装・検証）
- ブランチ: `feature/empty-db-baseline`（develop から派生）
- リリース: 他の修正と合わせて v2.6.1（リリース直前に別途承認）
- 試作の記録: スクラッチパッド `db-proto/result.md`（作業用。要点は本書 ステップ 2 に転記）
- 前提となる記録: [T20261127-modernize-stack.md](T20261127-modernize-stack.md)（Gate 2 で別タスクとした「空の MariaDB への V0.1.0 適用の失敗」）、`T20261127-modernize-stack-attachments/stage2.md`（失敗の初回記録）
- 起票予定: なし（独自方式の導入ではなく、Flyway 公式機能の利用。依存の追加もない。ADR は不要と考える。要否は承認者が判断）

---

## Gate 1: 設計の承認

### レビュアー向けサマリ
- **判断してほしいこと**: 次の 5 点を選んでほしい。推奨を太字で示す。詳細と根拠は AI 作業ログ（3.1〜3.3）。
  1. **方針**: (a) **B 接頭辞の baseline migration を本番用の `locations` にだけ追加する（推奨）** / (b) 文書化だけにする（案 A と D の組合せ） / (c) `beforeMigrate` コールバックで先に正しい DDL を作る。
  2. **本番スキーマの読み取り取得と比較**: (a) **読み取りのみで取得し、B の内容と照合してから B を確定する（推奨）** / (b) 取得せず、V0.1.0 の型だけ直したスキーマと一致することだけを根拠に B を確定する。取得するのは本番 DB の表定義と `flyway_schema_history`、および本番サーバ上の `release/config/application-prod.yml` の Flyway 設定のみ（読み取り。本番への操作にあたるため承認が要る）。
  3. **自動テストへの組み込み（Testcontainers の依存追加）**: (a) **追加しない。手元の Docker で行う検証手順を文書に残す（推奨）** / (b) test スコープで `Testcontainers`（MariaDB）を追加し、空 DB への適用を自動テスト化する / (c) 後続タスクにする。
  4. **B の版の運用**: (a) **B は作成時の最新の V の版（B0.4.8）で固定し、以降の V は従来どおり追加する。B の作り直しは、古い V を畳みたくなったときだけ（推奨）** / (b) リリースごとに B を最新版へ作り直す。
  5. **空 DB からの構築手順の置き場**: (a) **`CONTRIBUTING.md` に新しい節を追加し、`CLAUDE.md` の永続化の項からそこへリンクする（推奨）** / (b) `README.md` に置く / (c) `docs/` に専用ファイルを新設する。
- **重要な変更ポイント**:
  1. 原因は `V0.1.0` の `company.industry_id`（`INT(10)`、符号あり）と `industry.id`（`BIGINT UNSIGNED`）を結ぶ外部キーの型不一致。空の MariaDB 10.7.3 で Error 1005（errno 150）になることを再現した。
  2. 新規に `src/main/resources/db/baseline/B0.4.8__baseline.sql`（全表のスキーマと、V が投入する初期データ 4 表）を 1 本追加し、`application-prod.yml` の `spring.flyway.locations` にそのディレクトリを足す。dev の `locations` は変えないので、H2 の経路は変わらない（設定の読みによる。テストの実行はしていない）。
  3. 試作（MariaDB 10.7.3、Flyway 12.4.0 無償版）で、空 DB では B だけが適用され以降の V だけが続くこと、履歴がある DB では B が無視され何も適用されないこと（validate・migrate とも成功、履歴表・スキーマは不変）、B 経由のスキーマと V 経由のスキーマが一致することを確かめた。
  4. 既存の V ファイルは編集しない。本番の履歴表とチェックサムは変わらない（試作で確認）。
  5. B は「V0.1.0 の型だけ直して baseline 0.1.0 から全 V を適用した DB」のダンプから作る。この手順を文書に残す。ただし本番の実スキーマが V0.1.0 と一致している保証はなく、確かめるには上記 2 の読み取りが要る。
- **確認してほしい観点**:
  1. B を作るために本番のスキーマを読み取る承認（判断 2）。取得するものと、取得しないもの（データ行・資格情報）の範囲が妥当か。
  2. 本番の実スキーマが V0.1.0 と食い違っていた場合の扱い。B を本番に合わせる前提でよいか（本番を直す変更は本タスクに含めない）。
  3. アプリ（Spring Boot）の実起動での確認は未実施で、Flyway API を直接呼んだ試作で代えている。これを許容してよいか（理由と代替は 3.8）。

### 重点観点
- 影響範囲分析（参照層 / 状態層 / データ層）の網羅: 3.4
- 三本柱（テスト戦略 / セキュリティ方針 / ドキュメント計画）の確認・更新: 3.5、3.6
- スコープ確定（コア / 後回し / 対象外）: 3.7 の完了条件、3.10 のスコープ外
- 依存追加判断（該当時のみ）: 本案は依存を追加しない。Testcontainers を入れるかは判断 3 で決める（入れる場合は context7 等で最新の推奨を確認してから）
- 完了条件（機能要件 / テスト要件 / ドキュメント要件 / スコープ外）: 3.7
- 事実と推測の区別: 試作で確かめたこと（ステップ 2）と、確かめられなかったこと（3.9）を分けて記載した

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-29 |
| 回答日 | 2026-11-29 |
| **結論** | **合格** |
| **コメント** | 「決定事項 1〜5 はすべて推奨案」。1=B 接頭辞の baseline migration を本番用の locations にだけ追加、2=本番スキーマを読み取りで取得して B と照合してから確定、3=Testcontainers は追加せず Docker での検証手順を文書に残す、4=B0.4.8 で固定、5=CONTRIBUTING.md に節を追加し CLAUDE.md からリンク |

---

## Gate 2: 最終確認

### レビュアー向けサマリ
- **判断してほしいこと**: 実装と検証の結果を見て、develop へのマージと v2.6.1 のリリース準備に進めてよいか。
- **重要な変更ポイント**: Gate 1 通過後に記入する。
- **確認してほしい観点**: Gate 1 通過後に記入する。

### 重点観点
- 差分レビュー（B の中身と本番スキーマの照合結果、`application-prod.yml` の `locations`）
- 動作確認結果（手元の Docker による空 DB・履歴あり DB の検証記録）
- 副次影響（dev・test の H2 経路、prod 起動時の Flyway ログ）
- ドキュメント整合性（空 DB からの構築手順、`CLAUDE.md` の永続化の記述）

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-29 |
| 回答日 | 2026-11-29 |
| **結論** | **合格** |
| **コメント** | 「保留だった初期データは、本番のマスタも初期スキーマに含める」。ステップ 4 の 4.5 で対応 |

---

<details>
<summary>AI 作業ログ（ステップ 1〜5 の詳細・通常時は折りたたみ）</summary>

凡例: [試作で確認] = 手元の Docker で実行して確かめた。[リポジトリで確認] = ファイル・jar を読んで確かめた。[推測] = 状況証拠からの推定。[未確認] = 確かめられていない。

### ステップ 1: 把握・整理

#### 1.1 原因
- `V0.1.0__init_create.sql` の 4 行目 `industry.id` は `BIGINT UNSIGNED NOT NULL AUTO_INCREMENT`、16 行目 `company.industry_id` は `INT(10) NOT NULL`。26 行目の外部キー `fk_industry_id` で結ぶ [リポジトリで確認]。
- InnoDB の外部キーは、整数列の大きさと符号が一致している必要がある。MariaDB 10.7.3 の空 schema への適用は、`company` の作成で Error 1005（errno: 150 "Foreign key constraint is incorrectly formed"）になる [試作で確認。Flyway 12.4.0、Connector/J 9.7.0 と 26.10.0 の両方]。
- 他の外部キー（`document.edinet_code` など CHAR 同士、`*_id` が BIGINT UNSIGNED の `id` を参照する V0.2.0 以降）は、V0.1.0 の型だけ直した DDL から全 V を適用して成功したので、V0.1.0 以外に落ちるマイグレーションは見つからなかった [試作で確認。27 本が成功]。
- 空でないスキーマでは `baseline-on-migrate`（本番設定: `baseline-version: 0.1.0`）が V0.1.0 を飛ばすため問題にならない。空のスキーマでは baseline は働かず（Flyway のログ: "All configured schemas are empty; a baseline marker will not be added"）、V0.1.0 から流れて失敗する [試作で確認]。
- 失敗すると、MySQL 系の DDL は暗黙コミットされるため先に作られた表（`industry`）と履歴表が残る。やり直すには schema を作り直す [試作で確認]。
- なぜ今まで気付かなかったか: V0.1.0 の元は H2 用の初期化スクリプトで、H2 は符号・大きさの不一致で外部キーを拒否しない [推測。dev で毎回通っている事実から]。この DDL が実 MariaDB の空 DB に流れたことは一度もなかったと見られる [推測]。
- 本番の `company.industry_id` と `industry.id` の実際の型は不明 [未確認]。本番が V0.1.0 どおりに作られた保証はない。
- MySQL 8 では [未確認]。型不一致は MySQL 8 でも外部キーのエラーになる見込み [推測。公式マニュアルの要約による二次情報]。加えてマイグレーションは `ALTER TABLE IF EXISTS`（19 ファイル）や `CREATE INDEX IF NOT EXISTS` といった MariaDB 前提の構文を使うため、型を直しても MySQL 8 では別の箇所で落ちる見込み [推測。実行していない]。本タスクは MariaDB のみを対象にする。

#### 1.2 Flyway 設定の事実 [リポジトリで確認]
- `application-dev.yml`: `spring.flyway.locations: classpath:/db/migration, classpath:/db/dataset`。データソースは H2（`MODE=MySQL`）。`application.yml` の既定 profile は dev。
- `application-prod.yml`: `enabled: true`、`schemas: fundanalyzer`、`baseline-on-migrate: true`、`baseline-version: 0.1.0`、`baseline-description: Initial`、`locations: classpath:db/migration`。dataset は流れない。
- `src/test` に Flyway の設定はなく、`@ActiveProfiles("dev")` を使うテストがある。test 用の `application*.yml` は無い。
- `FlywayConfig` は `FlywayMigrationStrategy` で `migrate()` を呼びログを出すだけ。
- 依存は `spring-boot-starter-flyway` と `flyway-mysql`。Spring Boot 4.1.3 の管理版は Flyway 12.4.0、mysql-connector-j 26.10.0。
- `release/config/application-prod.yml`（本番サーバ上のファイル）はリポジトリに無く、内容は読めていない [未確認]。

#### 1.3 B 接頭辞の baseline migration（Flyway の公式機能）
- 公式ドキュメントの Feature Summary は無償版（Community）にも ✓ を付ける。古い記事には有償とするものがあり、情報源に食い違いがある [二次情報。公式ページの直接取得は接続エラーで失敗]。
- 実機では、ライセンスキーなしの Flyway 12.4.0 で B 接頭辞のファイルが適用・無視された [試作で確認]。無償版で動作する根拠はこの実行結果による。
- 仕様の要点（公式の説明の要約）: B 接頭辞のマイグレーションは新しい環境（履歴が空）にだけ使われ、適用履歴がある環境では無視される。その版以下の V は走らない。[試作で確認、二次情報と一致]。

### ステップ 2: プロトタイピング（DB の試作）
画面の変更はない。DB の動作を使い捨ての `mariadb:10.7.3`（Docker、127.0.0.1 のみ公開、使い捨ての資格情報）で確かめた。Flyway は 12.4.0（flyway-core・flyway-mysql）を Java から直接呼んだ（アプリは起動していない）。ドライバは主に 26.10.0（序盤は 9.7.0）。本番と同じ設定（baseline-on-migrate、baseline-version 0.1.0）を指定した。コンテナは終了後に削除した。

| # | 確かめたこと | 結果 |
|---|---|---|
| 0 | 失敗の再現（B なし、空 schema） | V0.1.0 が Error 1005 で失敗。再現した |
| a | 空 DB に、V の場所と B の場所を足した `locations` で migrate | B0.4.8 だけが適用（migrationsExecuted=1）。V0.1.0 〜 V0.4.7 は BELOW_BASELINE、V0.4.8 は BASELINE_IGNORED。履歴表は 1 行（version 0.4.8、type SQL_BASELINE）。試験用の V0.4.9 を足して再実行すると V0.4.9 だけが適用 |
| b | 本番相当の DB（V0.1.0 の型を直した DDL で 13 表を作り、baseline 0.1.0 から V0.1.1 〜 V0.4.8 の 27 本を適用）に B を足した `locations` | validate 成功、migrate は 0 件（"No migration necessary"）。履歴表（checksum を含む全行）とスキーマ dump が実行前後で一致。B は IGNORED で履歴に入らない。試験用の V0.4.9 を足すと V0.4.9 だけが適用され B は無視 |
| b' | 履歴が V0.4.3 までの DB（V0.4.4 〜 V0.4.8 が未適用）に B を足した `locations` | V0.4.4 〜 V0.4.8 の 5 本が通常どおり適用され、B は無視。最終スキーマは B 経由と一致 |
| c | B 経由の DB と、V 経由の DB のスキーマ | `mariadb-dump --no-data`（`flyway_schema_history` 除外、`AUTO_INCREMENT=n` 除去）の差分なし（387 行）。初期データ 4 表の全行の md5 と、全表の AUTO_INCREMENT の現在値も一致 |
| e | JAR 内の classpath 走査（`classpath:db/migration,classpath:db/baseline`、dataset 非指定） | 空 DB は B だけ適用、履歴あり DB は validate 成功・migrate 0 件。スキーマ一致 |
| d | dev・test（H2）への影響 | 実行はしていない。設定の読みで影響なしと判断（3.4） |

- 補足 1: 単独で `validate` を実行すると、未適用の V がある場合は B の有無に関わらず "Detected resolved migration not applied" で失敗する（B なしの対照実験で確認）。アプリは `migrate()` を呼ぶので影響しない [試作で確認]。
- 補足 2: V0.4.8 と B0.4.8 のように、同じ版番号の V と B が共存できる [試作で確認]。
- 補足 3: Flyway は MariaDB 10.7.3 を "MySQL 5.5" と表示する（Connector/J 9.7.0・26.10.0 とも）。動作には影響しなかった [試作で確認]。
- 補足 4: V が投入する初期データは `bs_subject` 3 行、`pl_subject` 16 行、`scraping_keyword` 16 行、`view_filter_setting` 1 行。`industry` は 0 行（アプリが取り込む）。スキーマだけの B ではこの 4 表が空になりアプリが動かなくなるため、B にはデータも含める [試作で確認]。
- 試作の不具合と対処（結果への影響なし）: 型の置換が最初は一致しなかった／CLI の文字セット指定漏れで日本語コメントが二重エンコードされた。どちらも直して DB を作り直し、上表はすべて作り直し後の結果。
- 作ったファイル（スクラッチパッド `db-proto/`）: `result.md`（記録）、`work/baseline/B0.4.8__baseline.sql`（372 行、CREATE TABLE 18、INSERT 36 行）、`make-baseline.sh`、`dump-schema.sh`、`run.sh`、`sql.sh`、`runner/Run.java`。

### ステップ 3: 設計（影響設計＋テスト設計）

#### 3.1 原因と対処案の比較
| 案 | 内容 | 空 DB から自動再現 | 本番の履歴・チェックサム | dev・test（H2） | 保守 | 既存規約（V は編集しない） |
|---|---|---|---|---|---|---|
| A 文書化のみ | 「型を直した DDL を先に流し、baseline 0.1.0 で migrate」と書く。コードは変えない | できない（手作業） | 影響なし | 影響なし | 小。手順が人に依存し、手作業の誤りが入りうる | 整合 |
| B B 接頭辞の baseline migration | `db/baseline/B0.4.8__baseline.sql` を追加し、prod の `locations` にだけ足す | できる（試作 a） | 影響なし（試作 b・b'） | 影響なし見込み（`locations` を分ける。設定の読み） | 中。DDL を二重管理する（V 系列と B）。B の中身を本番と照合する手順が要る | 整合（既存ファイルを編集しない） |
| C beforeMigrate コールバック | `beforeMigrate.sql` に正しい型の `CREATE TABLE IF NOT EXISTS` を全表分書く。V0.1.0 は表があれば何もしない | できる [推測。試作していない] | チェックサムは変わらないが、毎回の migrate で走り、本番でも意図せず表を作る経路が増える | コールバックも `locations` 配下なので分離に工夫が要る | 中から大。B と同量の DDL を依存順に書く。V0.1.0 を無効化する回避策で、仕組みが分かりにくい | 整合（回避策） |
| D 手順書と DDL の別置き | `docs/` に初期 DDL と手順（DDL を流す → baseline 0.1.0 で migrate）を置く | 手順どおりなら可 | 影響なし | 影響なし | 小から中。DDL が文書にあり、CI で検証されないため陳腐化しやすい | 整合 |

- 案 C は試作していない。比較は設計上の見積りで、実測の裏付けは A・B・D の一部にとどまる。

#### 3.2 推奨と理由
推奨は案 B。理由は次のとおり。
1. 空 DB から Flyway の `migrate` 一発で再現できる、公式機能の素直な使い方である（試作 a）。
2. 既存の V ファイルを触らない。本番の履歴・チェックサム・スキーマは変わらず（試作 b・b'）、「既存ファイルは編集せず新規を追加する」規約と整合する。
3. dev・test の H2 経路は `locations` を分ければ変わらない（設定の読み）。
4. デファクトスタンダード優先ルールの優先順位 2（利用中のツールが公式に備える機能）に当たり、独自方式ではない。

案 B の価値が小さい（空 DB を作る予定がない）と承認者が判断するなら、案 A と D（手順書のみ）で足りる。その場合は 3.7 の B 関連の項目を外す。

B の設計:
- 置き場: `src/main/resources/db/baseline/B0.4.8__baseline.sql`。`db/migration` の下には置かない（Flyway は `locations` を再帰的に走査するため、dev の `locations`（`classpath:/db/migration`）に読まれてしまう）。
- 内容: V0.1.0 の型だけ直した DDL から全 V を適用した DB の、全表のスキーマと初期データ 4 表。先頭に `SET FOREIGN_KEY_CHECKS = 0;`、末尾に `= 1;`（ダンプの表順は外部キー先が後になるため）。トリガ・ルーチン・ビューは無い。
- 設定: `application-prod.yml` の `locations` を `classpath:db/migration,classpath:db/baseline` にする。`baseline-on-migrate` と `baseline-version` は変えない。
- 履歴表: 空 DB の履歴は B0.4.8 の 1 行（SQL_BASELINE）から始まる。既存の本番は変わらない。

#### 3.3 本番への影響（チェックサム・validate・履歴表）
- チェックサム: 既存の V ファイルは一切変更しないので、本番の履歴表のチェックサムと一致し続ける [試作 b で、履歴表の全行が実行前後で一致]。
- validate: B を `locations` に足しても `validate`・`migrate`（アプリが起動時に呼ぶ検証を含む）は成功し、`ignoreMigrationPatterns` などの追加設定は不要だった [試作 b、e]。B は info 上 `IGNORED` と表示されるが警告・エラーにはならない。
- 履歴表: 既存の本番では B の行は追加されない（試作 b）。V0.4.9 以降は従来どおり適用される（試作 b）。
- 本番の履歴が V0.4.8 に届いていなくても（途中までの DB）、B は無視され残りの V が通常どおり適用される（試作 b'）。
- ロールバック: B を含む jar から B を含まない旧 jar に戻しても、本番の履歴表・スキーマは変わっていないので互換は保たれる [試作 b から推測。旧 jar での実起動は未確認]。
- 本番で B が使われる唯一の場面は、履歴表が無い空の schema への初回適用で、これは本番の通常運用では起きない。
- 未確認: 本番サーバ上の `release/config/application-prod.yml` が `spring.flyway.locations` を上書きしていた場合は、そこにも B の場所を足さないと空 DB で効かない（本番の既存運用には影響しない）。本番の `flyway_schema_history` の実際の内容（baseline 行が 0.1.0 であること）も依頼文の前提を読み取りで確かめる必要がある。

#### 3.4 影響範囲分析とインフラ影響チェック

**参照層（該当なし）**: Java のシンボル・SQL の列名・型は変えない。B は新規の SQL ファイルで、Doma の SQL 規約ファイル（`META-INF/github/...`）とは別の場所にあり、アプリのコードから参照されない。`application-prod.yml` の設定値を 1 つ変える。

**状態層（該当なし）**: ステータス値・遷移ルールは変えない。

**データ層（該当）**: 変更属性は「データの形（スキーマ）」ではなく「スキーマ定義の複製」。
| 対象 | 影響 | 確認方法 |
|---|---|---|
| 既存の本番データ・履歴表 | 変更なし | 試作 b（履歴表・スキーマの前後一致）。本番での確認は読み取りのみで、判断 2 の承認後 |
| B のスキーマと V 経由のスキーマの一致 | 一致を要件とする | `mariadb-dump --no-data` の差分（試作 c）。リリース前に再実行 |
| B の中身と本番の実スキーマの一致 | 未確認 | 本番の `SHOW CREATE TABLE`（読み取り）との差分。判断 2 |
| 初期データ（4 表）の一致 | 一致を要件とする | 行の md5（試作 c）。本番の値は利用者が変更しうる（例: `view_filter_setting`）ため、B の初期データは本番ではなく V 経由の未編集の DB から作る |
| dev・test の H2 | 変更なし | `application-dev.yml` の `locations` に B の場所が含まれないこと（設定の読み）。リリース前に `./mvnw test -DexcludedGroups=playwright` を実行して件数を確認 |

**インフラ影響チェック（infra-impact-checklist.md、A〜J）**
| カテゴリ | 判定 | 内容 |
|---|---|---|
| A 処理時間・タイムアウト | 該当なし | 既存の本番の起動時間は変わらない（B は走らない。走査対象のファイルが 1 本増えるのみ） |
| B 外部サービス連携 | 該当なし | 外部通信は変えない。検証で Docker Hub から `mariadb:10.7.3` を取得する（開発時のみ） |
| C データストア・スキーマ移行 | 該当 | 既存の本番のスキーマは変えない。切り戻し: 設定と jar を戻すだけで DB は不変。バックアップ: 本番の変更を伴わないため新規の取得は不要と考えるが、v2.6.1 のリリース手順（親タスクの方針）に従う。ドライラン: 手元の Docker で空 DB・履歴あり DB の両方を検証する（ステップ 2 の手順を再実行） |
| D バッチ・非同期処理 | 該当なし | 変えない |
| E リソース | 該当なし | B は走らない |
| F 可用性・障害許容 | 該当なし | 変えない |
| G セキュリティ・認証認可 | 該当なし | 認証・権限・シークレットは変えない。B に資格情報や個人情報は含まれない（スキーマと初期データのみ）。3.5 参照 |
| H 監視・ロギング・アラート | 該当なし | 起動時の Flyway ログに B が IGNORED と出る見込み（試作の info 出力。アプリのログ形式での確認は未実施） |
| I デプロイ・リリース | 該当 | v2.6.1 に同梱。`application-prod.yml` は jar 内の設定で、本番サーバ上の `release/config/application-prod.yml` の上書きの有無は未確認（3.3） |
| J 互換性・依存関係 | 該当 | 依存の追加なし。Flyway 12.4.0（Spring Boot 4.1.3 の管理版）の B 接頭辞機能は無償版で動作した（試作）。将来 Flyway の版を上げる際は、同じ検証手順で B の動作を再確認する |

#### 3.5 三本柱の差分

**テスト戦略**
- 採用: 手元の Docker（`mariadb:10.7.3`）による、空 DB と履歴あり DB の検証（ステップ 2 の a・b・c・e を再実行）。既存の H2 のテスト一式の実行（影響がないことの確認）。
- 採用しない（判断 3 で変更可）: Testcontainers による自動テスト。理由: 依存の追加が要る。CI は GitHub Actions の `windows-latest` で、Linux コンテナ（`mariadb:10.7.3`）を使えるか未確認で、使えない見込み [推測。runner の Docker 対応は確認していない]。コスト対効果として、B の作り直しは稀なため手元検証で代える。
- 取り込む場合の注意: `org.testcontainers:mariadb` と Spring Boot 4.1 向けの Testcontainers の依存名・API は未確認 [未確認]。導入する場合は context7 や公式ドキュメントで確認し、ADR を起票する。

**セキュリティ方針**
- 機密情報: B に資格情報・個人情報を含めない（スキーマと、V が投入する固定の初期データのみ）。検証用の DB の資格情報は使い捨てで、リポジトリにも文書にも書かない（手順では環境変数または一時的な乱数を使う）。
- 本番への読み取り（判断 2）: 表定義と履歴表のみ。データ行・資格情報・環境変数は取得しない。取得結果は資格情報を含まないことを確認してから記録に残す。
- SQL: B は固定の DDL と INSERT で、ユーザー入力を取り込まない。

**ドキュメント計画**: 3.6 のとおり。

#### 3.6 設計ドキュメント更新
- 新規または更新（実装時）: 空 DB からの構築手順と B の作り方を `CONTRIBUTING.md` に新しい節として追加する（判断 5 の推奨。ビルド・テストの節の近く）。`CLAUDE.md` の永続化の項に「B は `db/baseline/` にあり、prod の `locations` のみ。V0.1.0 は編集しない」という趣旨の 1 項とリンクを足す。
- 手順に含める内容: (1) 空 DB の作り方（`mariadb:10.7.3` を起動、空の schema を作る、prod の設定で起動すると B から適用される）、(2) B の作り方（下記 3.6.1）、(3) 検証（空 DB と履歴あり DB）、(4) MariaDB 専用であること（MySQL 8 は対象外）。
- 更新しない: `docs/notes/*` の既存記録（履歴）、`develop/document/*.drawio`（テーブル構成は変わらない）。`CHANGELOG.md` はリリース時に追記する。
- 文書の記述規約: 陳腐化する記載（時制表現・進捗・個別タスクへの言及）を書かない。

##### 3.6.1 B の中身の作り方（手順）
なお、本番との差が見つかったため、スキーマ部分の取り方は 4.2 のとおり本番の表定義に置き換わった（正本は `CONTRIBUTING.md`）。以下は Gate 1 時点の手順。
目的: V0.1.0 〜 最新の V を適用した後のスキーマと初期データを、再現可能な形で `B<最新の V の版>__baseline.sql` にする。

1. 使い捨ての `mariadb:10.7.3` を起動する（例。ポートは 3306 を避ける。資格情報はその場の乱数で、ファイルに残さない）。
   ```bash
   PW="$(openssl rand -hex 8)"
   docker run -d --name fa-baseline-gen -e MARIADB_ROOT_PASSWORD="$PW" -p 127.0.0.1:33306:3306 \
     mariadb:10.7.3 --character-set-server=utf8mb4 --collation-server=utf8mb4_general_ci
   ```
2. 空の schema を作り、V0.1.0 の `company.industry_id` だけ `BIGINT UNSIGNED` に直した DDL（リポジトリのファイルは変えず、一時ファイルで直す）を流す。mariadb CLI には `--default-character-set=utf8mb4` を付ける（付けないと日本語コメントが二重エンコードされる）。
3. 本番と同じ設定（`baseline-on-migrate: true`、`baseline-version: 0.1.0`、`locations` は `db/migration` のみ）で Flyway を実行し、V0.1.1 以降を適用する。この DB を「V 経由の DB」とする。
4. スキーマを出力する: `mariadb-dump --default-character-set=utf8mb4 --no-data --skip-comments --compact --skip-triggers --ignore-table=<schema>.flyway_schema_history <schema>`。出力から `AUTO_INCREMENT=n` と、`/*!40101 SET ...*/` の行を除く。
5. 行のある表（初期データ）だけを出力する: `mariadb-dump ... --no-create-info --skip-extended-insert --complete-insert <schema> <表...>`。行のある表は `information_schema` の行数で判定する。初期データは、本番ではなく、この未編集の DB から作る（本番の値は利用者が変更しうる）。
6. 先頭に説明コメントと `SET FOREIGN_KEY_CHECKS = 0;`、末尾に `SET FOREIGN_KEY_CHECKS = 1;` を付けて `B<版>__baseline.sql` とする。版は、適用した最新の V と同じにする。
7. 検証（いずれも必須）: (a) 別の空 schema に B を含む `locations` で migrate し、B だけが適用されること。(b) その DB と「V 経由の DB」のスキーマ dump（手順 4 と同じ正規化）が一致すること、初期データ 4 表の全行が一致すること。(c) 履歴がある DB（V 経由の DB）に B を含む `locations` で validate と migrate を実行し、何も適用されず、履歴表・スキーマが不変であること。(d) 本番のスキーマ定義との差分（判断 2 を承認した場合）。
8. 片付け: `docker rm -f fa-baseline-gen`。

注意: 外部キー先の表が後ろに来ても作れるよう、`FOREIGN_KEY_CHECKS = 0` を使う。この間は外部キーの型の検証が緩むため、B の正しさはダンプ元の DB（外部キーが有効な状態で作られたもの）と、手順 7 の一致確認で担保する。

#### 3.7 テスト設計と完了条件

**テストケース（手元の Docker による検証。自然言語）**
1. 空の schema に、B なしの `locations` で migrate すると V0.1.0 が失敗する（失敗の再現。確認用）。
2. 空の schema に、B 入りの `locations` で migrate すると B だけが適用され、V0.1.0 〜 最新の V は適用されない。履歴表は 1 行。
3. 2 の後に、試験用の V を追加すると、その V だけが適用される。
4. 履歴がある DB に B 入りの `locations` で validate と migrate を実行すると、成功し、何も適用されず、履歴表とスキーマが不変。
5. 履歴が途中までの DB に B 入りの `locations` で migrate すると、未適用の V だけが適用され、B は履歴に入らない。
6. B 経由の DB と V 経由の DB でスキーマと初期データが一致する。
7. JAR 内の classpath 走査（`classpath:db/migration,classpath:db/baseline`）でも 2 と 4 が成り立つ。
8. dev・test の H2 のテスト一式が、変更前と同じ件数で通る（`./mvnw test -DexcludedGroups=playwright`。JAVA_HOME は JDK 25）。
9. （判断 2 を承認した場合）本番のスキーマ定義と B のスキーマの差分が無い、または差異の一覧が承認者に報告されている。
- 状態遷移マトリクス: 該当なし（状態層に該当しない）。

**完了条件**
- 機能要件: `db/baseline/B<版>__baseline.sql` の追加。`application-prod.yml` の `spring.flyway.locations` への追記。dev の `locations` は変更しない。
- テスト要件: 上記 1〜8 を実行して記録する（9 は判断 2 に従う）。結果は `T20261129-empty-db-baseline-attachments/` に残す。
- ドキュメント要件: 3.6 の更新（空 DB の構築手順、B の作り方、`CLAUDE.md` の追記）。
- スコープ外宣言: 3.10 のとおり。
- 本番への作業: 本番の読み取り（判断 2）以外は行わない。リリースは別途承認。

#### 3.8 リリース（v2.6.1）と、実起動での確認の扱い
- v2.6.1 に他の修正と合わせて入れる。ロールバックは親タスク（T20261127）のリリース手順に従う（B を含む jar から戻しても DB は不変）。
- アプリ（Spring Boot）の実起動での Flyway の確認は、試作では行っていない [未確認]。理由: アプリは `migrate()` を呼ぶだけで、試作は同じ Flyway API を直接呼んだため。実装後に、手元の Docker で prod プロファイル相当の接続（資格情報は環境変数、接続先は Docker のポート）でアプリを起動し、空 DB と履歴あり DB の両方で Flyway のログを確認することを、完了条件のテスト要件 2・4 の一部に含める。

#### 3.9 確かめられなかった点
1. 本番の `company.industry_id` / `industry.id` の実際の型、本番のスキーマ全体と B の一致（本番へ接続していない。判断 2）。
2. 本番サーバ上の `release/config/application-prod.yml` の Flyway 設定（`locations` の上書き有無）。
3. 本番の `flyway_schema_history` の実内容（baseline 行が 0.1.0 であること）。依頼文の前提によった。
4. アプリ（Spring Boot）の実起動経由での Flyway の挙動。
5. dev・test（H2）への影響の実行確認。設定の読みで判断した。
6. 案 C（コールバック）の実機での動作。試作していない。
7. MySQL 8 での挙動、および「どの版から型不一致が失敗するか」（MariaDB 10.7.3 のみ確認）。
8. Flyway の B 接頭辞に関する公式ページの直接取得（接続エラー）。無償版での動作は実機で確認したが、公式の仕様記述は二次情報による。
9. CI（GitHub Actions の `windows-latest`）で Docker の Linux コンテナが使えるか、Spring Boot 4.1 向けの Testcontainers の依存名。
10. 試作のドライバは Connector/J 26.10.0 と 9.7.0 で、プロトコル依存の protobuf は管理版（4.36.1）ではなくローカルにある 4.31.1 で代用した。結果に影響しない見込み [推測]。

#### 3.10 スコープ外
- V0.1.0 の編集、本番スキーマの変更、本番の型の修正。
- MySQL 8 への対応（MariaDB 専用の構文を含むため別問題）。
- dev・dataset（`db/dataset`）の変更。dataset は prod の `locations` に含めない。
- Testcontainers の導入（判断 3 で承認された場合を除く）。
- 本番リリースと本番での動作確認（別途承認）。

### ステップ 4: 実行サイクル

凡例は冒頭のとおり。検証の環境は、`mariadb:10.7.3`（Docker、コンテナ名 `fa-dbimpl-1`、127.0.0.1 のみ公開、使い捨ての資格情報）、Flyway 12.4.0、Connector/J 26.10.0（Spring Boot 4.1.3 の管理版）、JDK 25。検証の出力の抜粋は `T20261129-empty-db-baseline-attachments/verification-output.txt`、差分の生出力は同 `schema-diff-raw.txt`。

#### 4.1 本番スキーマの読み取りと B（試作）との差
本番から読み取りで取得したもの（データ行・資格情報は含まない）は、表定義（`mariadb-dump --no-data`、18 表と `flyway_schema_history`）と `flyway_schema_history` の 28 行（BASELINE 0.1.0 から V0.4.8、チェックサムつき）。本番サーバ上の外部設定 `application-prod.yml` に `flyway`・`locations`・`baseline` の記述は無かった（jar 内の設定がそのまま効く）。本番への接続は本作業では行っていない。

比較は、本番の表定義を空 DB に流した結果と、試作の B（V0.1.0 の型だけ直して V0.1.1〜V0.4.8 を適用した DB のダンプ）を同じ DB に流した結果を、`information_schema`（表・列・インデックス・外部キー・CHECK）と `mariadb-dump` の両方で突き合わせた。`flyway_schema_history` と `AUTO_INCREMENT` の値は比較から外した。

| 観点 | 本番 | 試作の B（V 経由） | 該当 |
|---|---|---|---|
| 表の有無 | 18 表（と履歴表） | 同じ 18 表 | 差なし。ビュー・トリガ・ルーチンは両方に無い |
| エンジン・行形式 | InnoDB / Dynamic | 同じ | 差なし |
| 文字コード・照合順序 | 全表・全文字列列が `utf8mb3` / `utf8mb3_general_ci` | 作成時の DB 既定に従う（試作では `utf8mb4`） | 全 18 表 |
| `id` 列の型 | `int(11)` | `bigint(20) unsigned` | `bs_subject`・`document`・`edinet_document`・`industry`・`minkabu`・`pl_subject`・`scraping_keyword` の 7 表 |
| `company.industry_id` | `int(10)`（`V0.1.0` の原文と同じ。参照先の `industry.id` が `int(11)`） | `bigint(20) unsigned`（`V0.1.0` の型を直した） | 1 列 |
| NULL 可否 | - | - | 差なし |
| 既定値 | `created_at`・`updated_at` に既定値なし | `DEFAULT curtime()` | `company`（2 列）・`document`（2 列）・`edinet_document`（`created_at`）・`edinet_list_view`（2 列）・`industry`・`minkabu`・`stock_price`（各 `created_at`）の計 10 列 |
| 既定値 | `scraping_keyword.created_at` は `current_timestamp()` | `curtime()` | 1 列 |
| 列コメント | `edinet_list_view.cant_scraped_id` は「未分析コード」、`not_analyzed_id` は「処理確認コード」 | 「未分析ID」「処理確認ID」 | 2 列 |
| 列の順序 | `valuation.submit_date` は 3 番目 | 13 番目（以降の列の位置も 1 つずつずれる） | `valuation` |
| インデックスの有無 | `document.index_submit_date`（`submit_date`）、`edinet_document.index_submit_date_time`（`submit_date_time`）がある | 無い。代わりに `edinet_document.idx_doc_type_code`（`doc_type_code`）がある | 3 本 |
| インデックス名（定義は同じ） | 自動名（`code`・`document_id`・`doc_id`・`outline_subject_id`・`keyword`・`name`・`submit_date`・`company_code`・`company_code_target_date_source_of`・`industry_id`・`edinet_code`）と `index_document_type_code` | `uk_*`・`fk_*`・`idx_document_type_code` | `bs_subject`・`company`（2）・`document`（3）・`edinet_document`・`edinet_list_view`・`industry`・`minkabu`・`pl_subject`・`scraping_keyword`・`stock_price` |
| 外部キー | `company_ibfk_1`、`document_ibfk_1`（列・参照先・`RESTRICT` は同じ） | `fk_industry_id`、`fk_document_edinet_code` | 名前のみ 2 本 |
| CHECK | `document.downloaded`・`decoded` は列定義内の `IN ('0','1','5','9')` のみ。`financial_statement.created_type` に CHECK なし | 列定義内 `IN ('0','1','9')` に加え、名前つきの `downloaded_check`・`decoded_check`（`'5'` を含む）が重複して存在。`created_type` に `IN ('0','1')` | `document`、`financial_statement` |

- 他の表（`analysis_result`・`corporate_view`・`investment_indicator`・`system_event`・`valuation_view`・`view_filter_setting`）は、文字コード以外に差が無い。
- 結論: 試作の B は本番と一致していなかった（設計の 3.2 が前提としていた「V0.1.0 の型だけ直した DDL から全 V」は本番の実スキーマと別物）。設計の方針（B を本番に合わせる）に従い、B のスキーマ部分は本番の表定義から作る。

#### 4.2 B の作成
- `src/main/resources/db/baseline/B0.4.8__baseline.sql`（372 行、`CREATE TABLE` 18、`INSERT` 36）。スキーマ部分は本番の表定義を空 DB に流し、`mariadb-dump --no-data --skip-comments --compact --skip-triggers`（`flyway_schema_history` 除外、`AUTO_INCREMENT=n` 除去、`/*!40101 SET ...*/` 行除去）で出力した。表の文字コードは本番どおり `utf8mb3` を明示するため、DB の既定文字コードに依存しない。
- （Gate 2 後に、マスタ 4 表は本番の行へ差し替えた。4.5。以下は差し替え前の記録）初期データは V 由来の DB（V0.1.0 の型だけ直して V0.1.1〜V0.4.8 を適用）から、行のある 4 表（`bs_subject` 3、`pl_subject` 16、`scraping_keyword` 16、`view_filter_setting` 1）を `INSERT` で出力した。`created_at`・`updated_at` は生成時刻を埋め込まないよう除き、既定値に任せる。この 36 行が本番の表定義（`int(11)` の `id`、`utf8mb3`）に入り、V 由来の DB と一致することを確認した（4.3 a）。
- `application-prod.yml` の `spring.flyway.locations` を `classpath:db/migration,classpath:db/baseline` にした。`application-dev.yml`・既存の V ファイル・`db/dataset` は変更していない（`git diff` で 0 件）。
- 3.6.1 の手順（V 由来の DB のダンプから B を作る）は、本番との差が見つかったため上記のスキーマの取り方に置き換わった。手順の正本は `CONTRIBUTING.md` の「空の DB からの構築と検証」。

#### 4.3 検証（3.7 のテストケースとの対応）
| # | 確かめたこと | 結果 |
|---|---|---|
| a（2・6） | 空 DB に Flyway（`db/migration` と `db/baseline` の `locations`）を流す | `migrationsExecuted=1`。履歴表は `B0.4.8` の 1 行（`SQL_BASELINE`）。V0.1.0〜V0.4.7 は `BELOW_BASELINE`、V0.4.8 は `BASELINE_IGNORED`。できたスキーマは本番の表定義と `mariadb-dump --no-data` の差分なし（332 行）。初期データは V 由来の DB と差分なし |
| b（4） | 本番を模した DB（本番の表定義 + `flyway_schema_history` を `prod-history.tsv` どおり 28 行で再現）に対する `validate` と `migrate` | `Successfully validated 30 migrations`（チェックサム検証が通り、リポジトリの V ファイルのチェックサムが本番の履歴と一致）。`Schema is up to date. No migration necessary.`、`migrationsExecuted=0`。B は `IGNORED`。履歴表（`installed_on` を含む全列）とスキーマは前後で一致 |
| c1（実起動） | prod プロファイルで jar（`./mvnw -DskipTests package`）を空 DB に対して起動 | Flyway は a と同じ結果（B だけ適用）。`Started FundanalyzerApplication`、`/actuator/health` は `UP`、`/fundanalyzer/v3/index` は HTTP 200。履歴は 1 行、スキーマは本番の表定義と差分なし |
| c2（実起動） | 同じ jar を b の DB に対して起動 | Flyway は b と同じ結果（30 migrations validated、No migration necessary）。起動し、health は `UP`、画面は HTTP 200。履歴とスキーマは前後で一致 |
| d（8） | `./mvnw -B clean test -DexcludedGroups=playwright` | 1094 件、失敗 0、エラー 0、スキップ 0、`BUILD SUCCESS`。変更前の件数との比較は取っていない |

実起動（c1・c2）の条件:
- 接続先は環境変数 `SPRING_DATASOURCE_URL`・`SPRING_FLYWAY_URL`（`application-prod.yml` は `localhost:3306` を固定しているため）、資格情報は環境変数 `DB_USERNAME`・`DB_PASSWORD`（検証用コンテナの使い捨ての値）で渡した。ファイルには書いていない。
- `app.config.rest-client.*.base-uri`（`edinet`・`edinet-codelist`・`nikkei`・`kabuoji3`・`minkabu`・`yahoo-finance` の 6 つ）を `http://127.0.0.1:9`（到達できない）に上書きした。このアプリに Slack などの通知先の設定は無い（`src/main` の設定・コードに無いことを確認）。ポートは `--server.port=18890`・`--management.server.port=18990`。
- 起動を確かめて直ちに停止した。起動中の `lsof` で、DB（127.0.0.1 のポート）以外への確立済み・接続中の TCP は 0 件。ログに `ConnectException` や `127.0.0.1:9` の記録は無い。`WARN`・`ERROR` も 0 件。
- 起動できない設定上の理由は無かった。

#### 4.4 設計との差と保留
- 試作の B が本番と一致しなかった（4.1）。設計の方針どおり本番に合わせて B を作り直した。
- 保留（Gate 2 で解消。4.5 参照）: V が投入する初期データは 4 表の 36 行だけで、`db/dataset/V1.0.0__init_insert.sql`（dev 専用）が投入する業種・科目・キーワードは B に含まれない。本番の `bs_subject` の `AUTO_INCREMENT` は 30 で、V 由来の 3 行より多くの科目を持つと見られる（行は取得していない）。空の DB から構築したアプリは、この不足分を別途投入しないと決算の取り込みに必要な科目・キーワードが足りない可能性がある。3.2 の「スキーマだけの B ではアプリが動かなくなるため初期データも含める」は、V 由来の行だけでは十分でない。
- 保留: 本番 DB の既定文字コード（`CREATE DATABASE` 時の指定）は読み取っていない。B は表ごとに文字コードを明示するので表には影響しないが、空の DB 構築時の `flyway_schema_history` の文字コードは DB の既定に従う。
- 保留: 本番にだけ存在する `index_submit_date` などは B に取り込んだ（本番と一致させる方針）。V のマイグレーションが前提とするインデックス名（例: `uk_*`）が本番に存在しないため、将来 V でインデックス名を指定して変更・削除する場合は、本番の実名を使う必要がある。

#### 4.5 Gate 2 後の追加作業: 本番のマスタを初期スキーマに含める
Gate 2 の結論は合格で、コメントは「保留だった初期データは、本番のマスタも初期スキーマに含める」。本番から読み取りでマスタの行（`mariadb-dump --no-create-info --complete-insert --skip-extended-insert`、utf8mb4。`industry` 40、`bs_subject` 28、`pl_subject` 49、`scraping_keyword` 31、`view_filter_setting` 1、計 149 行）を受け取り、B の初期データを差し替えた。本番へは接続していない。

**照合（差し替え前）**: V 由来の 35 行（`bs_subject` 3、`pl_subject` 16、`scraping_keyword` 16）と、`view_filter_setting` 1 行を、本番の行と内容で突き合わせた。
| 表 | V 由来 | 本番に内容が含まれるか | 差 |
|---|---|---|---|
| `bs_subject` | 3 行（`id` 1〜3） | 3 行とも含まれる | `id` が違う（本番は 27〜29） |
| `pl_subject` | 16 行（`id` 1〜16） | 16 行とも含まれる | `id` が違う（本番は 34〜49） |
| `scraping_keyword` | 16 行（`id` 1〜16） | 16 行とも含まれる | `id` が違う（本番は 18〜33） |
| `industry` | 0 行 | - | 本番は 40 行 |
| `view_filter_setting` | 1 行 | 値が一致（120.00 / 10000.00 / 0.500 / 100.00 / 300） | 差なし。本番の `updated_at` は `V0.4.5` の適用時刻（2026-07-18 10:16:31）で、利用者による変更の形跡は無い |
- 内容に食い違い（同じ `keyword` で `remarks` や `priority` が違う、など）は無かった。本番にだけある行は `bs_subject` 25、`pl_subject` 33、`scraping_keyword` 15。`id` は本番では欠番がある（`bs_subject` の 26、`scraping_keyword` の 13・15）。
- 結論: V 由来の行は、`id` を除き本番の行に含まれる。本番の行を `id` ごと採用しても、V 由来の行の内容は失われない。以降の `V` が既存の行を参照する場合は、本番と V 由来で `id` が異なる点に注意する。

**目で確かめた結果**: 149 行すべてに、個人情報・資格情報・URL・環境固有のパス（ドライブ名やユーザーのパス）は無かった。内容は、業種名と係数（`operating_profit_weight`・`current_liabilities_ratio`・`cost_of_equity`）、XBRL の科目の ID と名称、スクレイピングのキーワード（`jpcrp_cor:...` 等）と備考。`password`・`secret`・`token`・`@`・`http` の文字列検索も 0 件。

**B の差し替え**: マスタ 4 表（148 行）は本番の `INSERT` 行をそのまま（`id` と `created_at` は本番の値）、`view_filter_setting` 1 行は V 由来の既定値（`updated_at` は除き既定値に任せる）。スキーマ部分は変更なし。B は 486 行（`CREATE TABLE` 18、`INSERT` 149）。生成は、本番の表定義を流した DB と取得した行、V 由来の DB から行った。

**検証（やり直し）**:
| # | 確かめたこと | 結果 |
|---|---|---|
| a | 空 DB に Flyway | `migrationsExecuted=1`、履歴は `0.4.8 baseline SQL_BASELINE`（チェックサム -866361968）の 1 行。スキーマは本番の表定義と差分なし。マスタ 4 表の 148 行は `prod-master.sql` と全列（`id`・`created_at` を含む）で一致。`view_filter_setting` は V 由来の既定値 |
| 2 | `AUTO_INCREMENT` の次の値 | `industry` 41（最大 40）、`bs_subject` 30（最大 29）、`pl_subject` 50（最大 49）、`scraping_keyword` 34（最大 33）。各表に 1 行 `INSERT` すると新しい `id` は 41・30・50・34 で、衝突しない |
| b | 本番を模した DB（表定義、履歴 28 行、マスタ 149 行） | `Successfully validated 30 migrations`、`No migration necessary`、`migrationsExecuted=0`。履歴・スキーマ・マスタ（`AUTO_INCREMENT` を含む全出力、514 行）が前後で一致 |
| c | prod プロファイルの実アプリを空 DB に対して起動（前回と同じ設定: 接続先とポートの上書き、`rest-client` の 6 つの `base-uri` を `http://127.0.0.1:9` に、起動確認後すぐ停止） | B だけ適用（`Successfully applied 1 migration`）。`Started FundanalyzerApplication in 6.382 seconds`、health は `UP`、画面は HTTP 200。DB 以外への確立済み接続 0、`WARN`・`ERROR`・`ConnectException` 0 件。起動後のスキーマとマスタ 4 表は本番と一致 |
| d | `./mvnw -B clean test -DexcludedGroups=playwright` | 1094 件、失敗 0、エラー 0、スキップ 0、`BUILD SUCCESS` |

### ステップ 5: 多軸検証
| 観点 | 結果 |
|---|---|
| コード品質 | B はスクリプトで本番の表定義と V 由来の初期データから生成し、手編集していない。生成時刻・資格情報を含まない。変更した設定は `application-prod.yml` の `locations` 1 行（説明コメントつき）。既存の V・dev の設定・dataset は未変更（`git diff` で確認） |
| テスト構造品質 | 自動テストは追加していない（判断 3 の (a)）。H2 のテスト 1094 件が通る。B の正しさは、空 DB・本番相当の DB に対する Flyway 直接実行と、jar での実起動の両方で、履歴表・スキーマの前後比較により確認した。Testcontainers を入れていないため、B と本番の一致は手元の検証手順に依存する |
| 機能完全性 | 3.7 の完了条件のうち、機能要件（B の追加、`locations` の追記、dev 未変更）、テスト要件（1・2・3・4・6・8 と 9 の本番スキーマとの差の一覧）、ドキュメント要件（`CONTRIBUTING.md`・`CLAUDE.md`）を実施した。5（履歴が途中までの DB）・7（JAR 内の走査の Flyway 直接実行）は、ステップ 2 の試作の結果のままで、B0.4.8（本番に合わせたもの）では再実行していない。1（B なしでの失敗の再現）も同様 |
| セキュリティ | B は固定の DDL と `INSERT` で、資格情報・個人情報を含まない（`password` などの語を検索して 0 件）。本番へは接続せず、渡された読み取りの結果（表定義と履歴）だけを使った。検証は 127.0.0.1 のみ公開の使い捨てコンテナ、資格情報は環境変数のみ。実起動時に外部への通信は出していない（4.3） |
| ドキュメント整合性 | `CONTRIBUTING.md` に節を追加し、`CLAUDE.md` の永続化の項からリンクした。3.6.1 は 4.2 のとおり置き換わった。README の技術構成は変わらない |

### コミット・検証履歴
| コミット | 内容 |
|---|---|
| `1f2d077f` | Gate 1 の合格と決定事項 1〜5 を記録 |
| `99df66da` | B0.4.8 の追加と `application-prod.yml` の `locations` |
| `95cea294` | `CONTRIBUTING.md`・`CLAUDE.md` の追記 |
| `1eae69b0` | 本番スキーマとの差、実装と検証の結果の記録 |
| 以降（Gate 2 後） | B のマスタ差し替え、`CONTRIBUTING.md` の更新、本ファイルへの記録（4.5） |

</details>

---

## 添付ファイル参照（該当時のみ）
`T20261129-empty-db-baseline-attachments/` に、検証出力の抜粋（`verification-output.txt`）と、本番の表定義と試作の B の差分の生出力（`schema-diff-raw.txt`）を置いた。

## 差し戻し対応履歴（該当時のみ）
なし

## 更新履歴
| 日付 | 概要 |
|---|---|
| 2026-11-29 | 初版（Gate 1 依頼）。原因の再現、対処案 4 案の比較、B 接頭辞の baseline migration の試作結果、推奨、承認者が決める 5 点を記載 |
| 2026-11-29 | Gate 1 合格を記録。本番スキーマとの差の一覧、B0.4.8 の実装、Docker と実起動での検証、文書の更新を記載 |
| 2026-11-29 | Gate 2 合格を記録。本番のマスタを B に含める追加作業（照合・差し替え・検証・文書）を 4.5 に記載 |
