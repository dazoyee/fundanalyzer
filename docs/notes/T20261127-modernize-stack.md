# T20261127 — 技術スタック更新（Java 25 / Spring Boot 4.1.3 / Doma 3 / Tailwind 4 と新機能の活用）

## タスク要約（1 行）
Java 17・Spring Boot 3.1.0・Tailwind 3 の現行スタックを Java 25・Spring Boot 4.1.3・Tailwind 4 へ段階的に更新し、仮想スレッド・RestClient・record を活用できる状態にする（1 ブランチ・段階ごとのコミット・Gate は全体で 1 回ずつ）。

## Gate 進捗 早見表
| Gate | 状態 | 承認者 | 回答日 |
|---|---|---|---|
| Gate 1: 設計の承認 | 合格 | iori-oiso | 2026-11-28 |
| Gate 2: 最終確認   | 合格 | iori-oiso | 2026-11-28 |

## 影響範囲タイプ 早見
- 参照層: 該当（Lombok 値クラス・Doma エンティティの record 化で getter 参照が変わる。RestTemplate、Jackson、Security の API 差し替え）
- 状態層: 該当なし（ステータス値・遷移ルールは変えない。非同期実行の並行度は変わるためインフラ影響 D で扱う）
- データ層: 該当なし（スキーマ変更・マイグレーション追加なし。Flyway と Connector/J の版が上がるため MariaDB 10.7.3 との互換を実機検証する。インフラ影響 C・J で扱う）
- インフラ影響: A・B・C・D・E・F・G・H・I・J の全カテゴリが該当（詳細は 3.3）

## 関連
- 着手日: 2026-11-27 / 完了日: - / 担当: AI エージェント（計画）、実装は Claude サブエージェント（worktree 上）
- ブランチ: `feature/modernize-stack`（worktree `fundanalyzer-modernize-stack`）
- 事前計画ドキュメント: なし（本 md が一次情報源）。設計材料の調査 4 本（バックエンド版調査・バックエンド変更箇所・新機能 3 件・フロントエンドと CI/CD）は作業用で、本 md の 3.1〜3.6 に要点を転記してある
- 起票予定: `docs/adr/ADR-002`（スタック更新方針。Gate 1 通過と同時に起票、3.5 参照）

---

## Gate 1: 設計の承認

### レビュアー向けサマリ
- **判断してほしいこと**: 技術スタック全面更新を「段階 0（先行検証）＋ 9 段階・1 ブランチ・段階ごとのコミット」で進める設計、各段階の合格条件と「止まって相談する条件」、本番リリースの概略（詳細は別途承認）を承認してよいか。
- **重要な変更ポイント**:
  1. 到達点は Spring Boot 4.1.3 / Java 25 / Doma 3 / Spring Cloud 2025.1.5。3.1.0 → 3.5.16 を経由し、Java 25 への切替は Boot 3.5 化と別段階に分けた（失敗の切り分けのため）。使い捨てのスパイク（段階 0）で「Boot 4.1.3 ＋ doma-spring-boot 3.0.0 ＋ Doma 3 ＋ Java 25」の DAO が動くことを確かめ、成立した（2026-11-28 実施。代表エンティティでの検証で、本体の全 DAO と MariaDB は ②・⑤ で確かめる）。
  2. 新機能は 3 件。RestClient（HTTP 実装は JDK HttpClient、EDINET の「リダイレクトを追わず 3xx を失敗にする」仕様を既存テストで守る）、仮想スレッド（同時実行数の上限 50 を明示して保つ）、record 化（Doma エンティティは Boot 4 移行後に 1〜2 件で試作し、成立したら独立コミットで全件）。
  3. フロントエンドは Node 26・Tailwind 4・各ライブラリを全更新。見た目は変えない方針で移行し、Playwright の基準画像は更新せずに通ることを目標にする。
  4. CI/CD は `pipeline.yml` を Java 25 へ更新し、Jenkins 関連ファイル（Jenkinsfile 3 本と `release/tool/release-for-jenkins.bat`）を削除、文書を実態に合わせる。
  5. 本番は MariaDB 10.7.3 据え置き。手元の Docker で `mariadb:10.7.3` を起動し、アプリを prod 相当の接続で実起動して、既存マイグレーション 28 本の全適用・主要画面・DAO の一巡と、「旧スタック（本番稼働版の jar）→ 新スタック → 旧スタック」の往復を検証する（手順 M、新しい依存は足さない）。本番サーバの JDK はシステム全体で Java 25 へ切り替える（事前にサーバ上の Java 利用状況を洗い出す）。リリース前に本番サーバでの予行ビルドと「CI のみ」実行を行い、失敗時の main・タグ・develop の戻し方を定める（3.7）。本番リリースは Gate 2 合格後に別途承認を得る。
- **確認してほしい観点**:
  1. 段階順序（Java 25 切替を Boot 3.5 化と分離した 9 段階構成）と、段階 0 のスパイクを最初に置く判断が妥当か。スパイクが通らなかった場合の選択肢（3.2 段階 0）はユーザー判断になる。
  2. Spring Boot 4.1 のサポート期限は 2027-07-31 とされるが二次情報（endoflife.date）に基づき、公式の表は未確認である。4.1 から 4.2 への移行内容も未確認のため、「サポート終了前に 4.2 へ上げる作業」を本タスクのスコープ外とし、後続タスクとして扱うことで合意してよいか。
  3. record 化の方針（Optional を返す `getXxx()` は record に残す／Thymeleaf は `x.foo()` 形式に統一／record にしない型の線引き）と、Tailwind 4 によるブラウザ下限（Safari 16.4・Chrome 111・Firefox 128）・モバイルでの hover 挙動の変化を許容してよいか。

### 重点観点
- 影響範囲分析（参照層 / 状態層 / データ層）の網羅: 3.2
- 三本柱（テスト戦略 / セキュリティ方針 / ドキュメント計画）の確認・更新: 3.4、3.5
- スコープ確定（コア / 後回し / 対象外）: 3.6 の完了条件
- 依存追加判断: 3.3 の J.1。新規に加えるのは Boot 管理の starter 群と Maven プラグインの置換（git-commit-id の新 groupId）のみ。JDK HttpClient は標準ライブラリ。ADR-002 を Gate 1 通過と同時に起票する
- 完了条件（機能要件 / テスト要件 / ドキュメント要件 / スコープ外）: 3.6
- 検証エージェントによる確認結果: 実施（2026-11-28）。指摘 14 件（重大 3・中 7・軽微 4）を本版で反映した（一覧と反映先は 3.10）。

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso（プロジェクトオーナー） |
| レビュー依頼日 | 2026-11-28 |
| 回答日 | 2026-11-28 |
| **結論** | **合格** |
| **コメント** | 変更前後の比較表（As-Is / To-Be）の提示を求めたうえで、「この内容で進める」と回答。本番リリースは Gate 2 の後に別途承認する。 |

---

## Gate 2: 最終確認

### レビュアー向けサマリ
- **判断してほしいこと**: 段階 ①〜⑨ の実装と検証の結果を見て、develop へのマージと本番リリースの準備に進めてよいか。本番リリースそのものは、DB バックアップ・ロールバック手順・スモーク確認項目を示したうえで別途承認を得る。
- **重要な変更ポイント**:
  - 到達点は Java 25 / Spring Boot 4.1.3 / Doma 3.15.0 / Tailwind CSS 4 / Node 26。テストは 977 件から 1094 件、スクリーンショット回帰は 20 枚（差分 0%）。
  - 設計から変えた点: HTTP 実装は JDK HttpClient ではなく Apache HttpClient 5（読み取りタイムアウトの意味を保つため。承認済み）。Spring Cloud を外し `resilience4j-spring-boot4` を直接利用。`@Async` の上限 50 は、従来は効いていなかった制限を新たに課すもの。
  - 画面: lucide 1 のアイコン図形の改訂を受け入れ、基準画像を撮り直した（承認済み）。それ以外の見た目は Tailwind 3 系の値を互換設定で保つ。
  - MariaDB 10.7.3: 本番と同じ baseline 設定で全マイグレーションが適用され、旧版 v2.5.22 との往復（旧 → 新 → 旧）が成立した。
  - 独立レビューの指摘を受け、HTTP クライアントを JVM のプロキシ設定に従わせ、Cookie を持ち越さず、接続数の上限を 50 にした。
- **確認してほしい観点**:
  - 未検証の経路を受け入れられるか: 実際の EDINET・株価サイトとの通信、prod プロファイル（スケジューラ、接続プール）、本番の Windows、GitHub Actions の実行は、ローカルでは確かめていない。本番リリース時の予行とスモークで確かめる。
  - 既存の問題を別タスクにしてよいか: 空の MariaDB への `V0.1.0` 適用の失敗、書類ダウンロードの途中失敗でファイルが残る点、seed の固定日付、worktree でのビルドで `git.properties` が元リポジトリの HEAD を指す点、`CONTRIBUTING.md` の「Gate 3」の誤記、Maven 側の依存の脆弱性スキャン。
  - 受け入れ試験の報告書: [`T20261127-modernize-stack-attachments/uat-report.html`](T20261127-modernize-stack-attachments/uat-report.html)（31 項目。合格 26、注記あり 3、未実施 2、不合格 0）。試験中に「株価取得」の操作が 1 回実行され、株価サイトへ実リクエストが出た可能性がある（手元のメモリ DB のみ変化）。

### 重点観点
- 差分レビュー（段階ごとのコミットと完了条件の一致）
- 動作確認結果（エビデンス付き UAT 報告書。段階ごとの証跡を 1 本にまとめて提示する）
- 副次影響（スケジューラの並行化、画面の見た目、メトリクス名）
- ドキュメント整合性

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso（プロジェクトオーナー） |
| レビュー依頼日 | 2026-11-28 |
| 回答日 | 2026-11-28 |
| **結論** | **合格** |
| **コメント** | 「合格（リリース準備へ）」と回答。本番サーバの読み取り専用の調査を行い、DB バックアップ・ロールバック手順・スモーク確認項目を示したうえで、本番リリースは別途承認する。develop へのマージと本番への変更は、その承認まで行わない。 |

---

<details>
<summary>AI 作業ログ（ステップ 1〜5 の詳細・通常時は折りたたみ）</summary>

### ステップ 1: 把握・整理

#### 1.1 合意済みの決定（変更しない）
- 目的は新機能の活用。範囲はバックエンド、ビルド・静的解析、フロントエンド、CI/CD・配布のすべて。
- Java 17 → 25。Spring Boot 3.1.0 → 3.5.16（経由）→ 4.1.3（4.2.0 は公開直後のため見送り）。Spring Cloud 2025.0.x → 2025.1.5。Doma 2 → 3。doma-spring-boot は中継で 2 系、Boot 4 で 3.0.0。
- 新機能: 仮想スレッド、RestTemplate → RestClient、Lombok 値クラス → record（Doma エンティティも対象。Boot 4.1.3 ＋ Doma 3 への移行後に 1〜2 件で試作し、登録・検索・更新が成り立てば独立コミットで全件。成立しなければ止めてユーザーに相談）。
- フロントエンドは Tailwind 4 を含む全更新。
- 1 ブランチに段階ごとのコミット。Gate 1 と Gate 2 は全体で 1 回ずつ。
- 検証はテスト・静的解析・dev 起動での画面確認に加え、エビデンス付き UAT 報告書（HTML）を作り、段階ごとの証跡を 1 本にまとめて Gate 2 で提示する。
- 本番 DB の MariaDB 10.7.3 は据え置き。手元の Docker で MariaDB 10.7.3 を立て、既存マイグレーションを全適用して互換を検証する。通らなければ止めて相談する。
- 本番サーバ（Windows 11、HP-PAVILION）はシステム全体の JAVA_HOME と PATH を Java 25 へ切り替える。切替前にサーバ上で Java を使う他のサービスとツールを洗い出し、困るものがあれば相談する。
- Gate 2 合格後、本番リリース直前に、DB バックアップ・ロールバック手順・スモーク確認項目を示して別途承認を得てから、本番リリースと動作確認まで行う。
- 実装は Claude のサブエージェントが worktree 上で行う。

#### 1.2 確認済みの事実
- **基準件数（本書の数字はここだけ。他の箇所は「基準件数（1.2）」と参照する）**: 977 件。コミット f93cadaf（2.5.23-SNAPSHOT、直近リリース v2.5.22）、Java 17、`./mvnw test -DexcludedGroups=playwright -Dmaven.gitcommitid.skip=true` で失敗 0・エラー 0・スキップ 0、BUILD SUCCESS（2026-11-28 測定）。経緯: 早送り前（2.5.21-SNAPSHOT）の測定は 962 件。現行の git-commit-id-plugin 4.9.10 は worktree で失敗するため `-Dmaven.gitcommitid.skip=true` を付けた。
- 土台: 設計書の初版は 2.5.21-SNAPSHOT を前提に書いた。作業ブランチは develop の f93cadaf へ早送り済み。差分（`git diff 7408878e f93cadaf`）の要点は、`mockwebserver` の test スコープ化（077a98d6）、既定ユーザー自動生成の無効化（eb9ccbc7。`FundanalyzerApplication` と `SecurityConfigIntegrationTest`）、`AppConfig` の `retryJsoup` に `notRetryOn` 追加、minkabu の RateLimiter 値の変更、`StockInteractor` ほかの業務修正。
- 本番で稼働している版は、サーバ調査時点（2026-11-27）で v2.5.20（Corretto 17）。リリース時点で稼働版を再確認する（3.7）。サービスは nssm 管理で `C:\fundanalyzer\bin\start.bat` を起動。Elastic APM エージェントは起動引数から外されている。Jenkins は停止。ビルドと配布は GitHub Actions（`workflow_dispatch` のみ）と self-hosted runner。空きメモリ約 2.6GB。サーバ上の JDK 25 は別アプリ用の `C:\orbit\jdk` のみ。
- 手元の Mac に JDK 17 / 21 / 25 / 26、Node 26.4.0、Docker がある。
- 規模: main 208 / test 74 の Java ファイル、DAO 18、Doma SQL 63、Flyway 28 本、`@Observed` 107 箇所、`@Entity` 19（すべて `immutable=true`、うち 4 は既に record）、Lombok 使用 37 ファイル（早送り後も 37）。record 型を宣言するファイルは、早送り後の数え直しで main 50・test 1（初版の 57 は過大）。
- 現行コードの事実: pom に `maven-compiler-plugin` の設定がなく、Lombok と doma-processor を classpath の自動検出に頼っている（JDK 23 以降は既定で注釈処理が動かない）。`pipeline.yml` は CI と release の 2 ジョブ（CI は `windows-latest`、release は self-hosted）。CI は PMD・SpotBugs・JaCoCo・Checkstyle・Clover を実行しない。リポジトリに `.java-version`（内容 17）は存在し、`release/config/` は存在しない。
- EDINET のリダイレクト非追従は直近のリリース（v2.5.20、コミット 0c6657d8・9b7110c3・285190f9）で入った仕様。`EdinetClient.RecordFailurePredicate` は `FundanalyzerCircuitBreakerRecordException` かどうかだけを見ており、`RestClientResponseException` / `ResourceAccessException` / `UnknownContentTypeException` を catch してこの例外へ変換している。

#### 1.3 サポート期限に関する注意
- Spring Boot 4.1（4.1.3）の OSS サポート期限 2027-07-31 は二次情報（endoflife.date の API）で、spring.io 公式の表は取得できていない。Boot 3.5 は 2026-06-30 で OSS 終了済み（同じく二次情報）。Boot 4.0.x は 2026-12-31 終了とされ、後述の段階 0 の代替案としては実質使えない。
- Boot 4.1 から 4.2 への移行内容は調べていない。本記録では「4.2 へは小さな更新で上がれる」とは判断しない。4.2 化は後続タスクとし、スコープ外に明記する（3.6）。

### ステップ 2: プロトタイピング
該当なし（画面の見た目を変える設計ではない。技術的な成立性は段階 0 のスパイクで確かめる）。

### ステップ 3: 設計（影響設計＋テスト設計）

#### 3.1 段階計画と順序の根拠

| 段階 | 内容 | 実行環境 | 成果 |
|---|---|---|---|
| 0 | 先行検証スパイク（使い捨て、コミットしない） | JDK 25 | 成立可否と実測した版の記録 |
| ① | ビルド基盤 | Java 17 / Boot 3.1.0 のまま | コミット 1 |
| ② | Spring Boot 3.5.16 ＋ Doma 3（doma-spring-boot 2.4.0） | Java 17 | コミット 2 |
| ③ | Java 25 への切替 | Java 25 / Boot 3.5.16 | コミット 3 |
| ④ | RestTemplate → RestClient（JDK HttpClient） | Java 25 / Boot 3.5.16 | コミット 4 |
| ⑤ | Spring Boot 4.1.3 ＋ MariaDB 互換の Docker 検証 | Java 25 | コミット 5 |
| ⑥ | 仮想スレッド | Java 25 / Boot 4.1.3 | コミット 6 |
| ⑦ | record 化（⑦-a 値オブジェクト等 → ⑦-b エンティティ試作 → ⑦-c 全件） | 同上 | コミット 7〜 |
| ⑧ | フロントエンド全更新 | 同上 | コミット |
| ⑨ | CI/CD・配布スクリプト・文書 | 同上 | コミット |

出発点の案からの変更と理由:
- **段階 0 を新設して最初に置く**。Boot 4.1.3 ＋ doma-spring-boot 3.0.0 は実績がなく（3.0.0 は Boot 4.0.0 / Doma 3.11.1 でビルドされている）、DAO 実装の生成が止まるとリポジトリ全体が止まる。成否によって到達点そのものが変わるため、①〜④ に着手する前に確かめる。①の前に置く理由は、結果が段階 ② 以降の部品選定（Doma の版、doma-spring-boot の経路）を左右し、コストが小さい（使い捨てで本体に触れない）ため。
- **② と ③ を分けた**。出発点の案は「Boot 3.5.16 ＋ Java 25」を 1 段階にしていた。Boot 3.1 → 3.5 の互換崩れと Java 25 の互換崩れ（Lombok、Mockito・Byte Buddy、静的解析ツール）が同時に出ると切り分けられない。Boot 3.1.0 は Java 25 では動かないため、順序は Boot 3.5 が先、Java 25 が後になる。
- RestClient（④）を Boot 4 化（⑤）より前に置く案は維持。Framework 7 で `OkHttp3ClientHttpRequestFactory` が消えるため、先に済ませておけば ⑤ の差分が小さくなる。
- 仮想スレッド（⑥）は Boot 4 化の後。`AppConfig.executor()` の置換を Boot 4 の自動構成に合わせて一度で済ませるため。
- ① で Jenkinsfile の clover 記述は触らない。Jenkinsfile は ⑨ で削除するため二重作業になる。
- `pipeline.yml` は手動実行（`workflow_dispatch`）のみで、ブランチ上の push では動かない。そのため Java 25 化は ⑨ にまとめる。

**全段階に共通する合格条件**
- C1: `./mvnw test -DexcludedGroups=playwright` が全件成功し、件数が基準件数（1.2）を下回らない（段階内でテストを減らす場合は、理由と代替テストを証跡に残す）。
- C2: `./mvnw clean package -DskipTests` が成功する（frontend ビルドを含む）。
- C3: `./mvnw pmd:pmd pmd:cpd jacoco:report spotbugs:spotbugs` と `./mvnw checkstyle:check` が実行完了する。現行の指摘件数を ① の冒頭で記録して基準とし、基準を超える新規指摘は修正するか、理由を証跡に残す（これらは CI のゲートではなく報告系）。
- C4: dev プロファイルで起動し、Flyway 28 本の適用、Actuator の health が UP、`/v3/index` が 200 で表示される（② 以降の毎段階）。
- C5: テスト件数、起動ログ、画面のスクリーンショットを `T20261127-modernize-stack-attachments/` に残す（UAT 報告書の元データ）。
- 各段階を独立してビルド・テストが通る状態でコミットする。通らない状態でコミットしない。

**MariaDB 互換検証の手順（手順 M。② の初回と ⑤ の本検証で使う）**
前提: dev は H2（`doma.dialect: h2`）、prod は `jdbc:mysql://…`＋`doma.dialect: mysql`（`application-prod.yml`）で、pom に Testcontainers は無い。新しい依存（Testcontainers など）は追加せず、Docker とアプリの実起動で検証する。
1. Docker で `mariadb:10.7.3` を使い捨てで起動する（`docker run -d --name fa-mariadb -e MARIADB_ROOT_PASSWORD=… -e MARIADB_DATABASE=fundanalyzer -p 3306:3306 mariadb:10.7.3`。パスワードは手元の使い捨てで、リポジトリにコミットしない）。
2. アプリを `prod` プロファイル相当の接続設定で起動する。`application-prod.yml` は `spring.datasource.url`・`spring.flyway.url` を `jdbc:mysql://localhost:3306/fundanalyzer…` に固定し、資格情報を環境変数 `DB_USERNAME` / `DB_PASSWORD` で受ける。したがって接続先は既定の localhost:3306 のまま Docker のポート公開で一致させ、資格情報だけ環境変数で与える。別ポートを使う場合は起動引数 `--spring.datasource.url=…` と `--spring.flyway.url=…` の両方を上書きする。prod 固有の外部パス類は、dev 用の上書き（`app.settings.file.path.*`）と同じ値を起動引数で与える。ローカルの起動で prod の bind やスケジューラ（`@Profile("prod")`）が動く点は、外部サイトへ実リクエストが出るため、スケジューラ起動を許容してよいか着手時に確認する（許容しない場合は dev プロファイルに `--spring.datasource.*`・`--spring.flyway.*`・`--doma.dialect=mysql` を引数で足す方式にする）。
3. 起動ログで、Flyway 全 28 本の適用完了、検出された DB 名（MariaDB と判定され、警告が出ない）、アプリの起動完了（`Started FundanalyzerApplication`）、Actuator の health UP を確かめる。
4. 主要画面（`/v3/index`、`/v3/corporate?code=…`、`/v3/edinet-list`、`/v3/edinet-list-detail`、`/v3/analysis`）が表示されることを確かめる。DB が空だと表示が薄いため、`db/dataset` 相当のデータを投入するか、取り込み操作（次項）で用意する。
5. DAO を一通り通す操作を行う。登録・更新: `POST /v1/update/edinet-list`（提出書類一覧の登録）、`POST /v1/scrape/date`・`POST /v1/scrape/id`（スクレイピング結果の登録）、`POST /v1/analyze/date`（分析結果の登録）、`POST /v2/import/stock/date`（株価の登録）、`POST /v2/evaluate`（評価の登録）、`POST /v1/update/all-done/status`（状態の更新）。外部サイトへ実リクエストが出る操作は、dev の seed データに対する範囲に限る。ビュー更新（バッチ upsert）: `GET /v1/update/corporate/view`、`GET /v1/update/edinet/view`。`SystemEvent` の記録は、いずれかの操作が失敗したときに `/v3/index` の直近システムイベントへ出ることで確認する。検索・ページング: `/v3/index` の会社一覧（タブ切替・ページング）、`/v3/edinet-list` の一覧。再計算 SQL: `GET /v1/admin/analysis/recalculate/preview` と `POST /v1/admin/analysis/recalculate`。エンドポイントは着手時に Controller と突き合わせて手順書へ写す。
6. 証跡: 起動ログ全体、Flyway の検出 DB 名と警告の抜粋、各画面のスクリーンショット、実行した操作と HTTP ステータスの一覧を `T20261127-modernize-stack-attachments/` に残す。

#### 3.2 段階ごとの変更対象・合格条件・止まって相談する条件

**段階 0: 先行検証スパイク**
- 内容: 使い捨ての作業コピー（アプリ本体とは別の最小 Maven プロジェクト）で、次の 2 通りの組み合わせを JDK 25 でビルドし、H2 で DAO を動かす。コミットも push もしない。
  - 脚 A: Boot 4.1.3 ＋ doma-spring-boot 3.0.0 ＋ Doma 3.15.0（doma-core / processor を明示）
  - 脚 B: Boot 3.5.16 ＋ doma-spring-boot 2.4.0 ＋ Doma 3.15.0（② ③ の前提の先取り）
- 試験対象: 本リポジトリの代表的な DAO（`SystemEventDao`、`DocumentDao` と各エンティティ・SQL ファイルをコピー）。`@Entity(immutable=true)` の `Result<E>` を返す insert / update、IDENTITY 生成キー、SQL ファイル方式の select、`@ConfigAutowireable` の取得元パッケージ、`@SpringBootTest` での起動を確認する。
- あわせて記録する: Boot 4.1.3 の管理版（Flyway、mysql-connector-j、Jackson、JUnit、Mockito、Lombok、Thymeleaf 周辺）。
- 合格条件: 脚 A で DAO 実装クラスが生成され、登録・検索・更新が H2 で通る。脚 B も同様。結果と実測した版を証跡に残す。
- 止まる条件（いずれもユーザーに相談する。自動で切り替えない）:
  - 脚 A で DAO 実装の生成、コンテキスト起動、登録・検索・更新のいずれかが通らない。選択肢は次のとおり。
    (a) doma-spring-boot を使わず Doma の設定クラスを自前で書く（優先順位 4 の独自実装にあたるため承認が要る）。
    (b) Boot 4.0.x へ下げる（サポート終了が 2026-12-31 とされており、実質的な延命にならない見込み）。
    (c) 到達点を Boot 3.5.16 に据え置く（OSS サポートは終了済み）。
  - 脚 B が通らない場合は、doma-spring-boot 2.4.0 以外の経路（Doma 3 の版を下げる、など）をユーザーに相談する。

- **実施結果（2026-11-28）: 脚 A・脚 B とも成立**。代表エンティティ数個を写した独立の Maven プロジェクトで検証した（本体は未変更）。
  - 脚 A（Boot 4.1.3 / doma-spring-boot 3.0.0 / Doma 3.15.0 / Lombok 1.18.48 / JDK 25）: DaoImpl が JDK 25 で生成され、H2 への insert・select・update のテスト 5 件が成功。
  - 脚 B（Boot 3.5.16 / doma-spring-boot 2.4.0 / Doma 3.15.0）: JDK 17 と JDK 25 の両方でテスト 5 件が成功。コード変更は不要。
  - Lombok の `@Entity(immutable = true)` と record の両方で `Result<E>` を返す insert・update が通る。record に `Optional<X> getFoo()` を残す形も通る。`ConfigAutowireable` の import 元は変わらない。
  - 必要だった設定: `annotationProcessorPaths` に lombok → doma-processor の順で明示。Boot 4 では `spring-boot-starter-flyway` を追加。
  - 注意点: 一部の列だけを持つエンティティへの `select *` は DOMA2238 で失敗する（`/*%expand*/*` で通る）。本体の SQL 63 本で該当が無いかを ② で確かめる。
  - この検証で確かめていないもの: 本体の全 DAO 18 本、バッチ INSERT、MariaDB、本体のマイグレーション 28 本。② と ⑤（手順 M）で確かめる。

**段階 ①: ビルド基盤（Java 17 / Boot 3.1.0）**
- 変更対象: `pom.xml`（1）、Maven Wrapper（`mvnw`、`mvnw.cmd`、`.mvn/wrapper/maven-wrapper.properties` の 3〜4 ファイル。Maven 3.9.16 系、`maven-wrapper-plugin` 3.3.4）。
  - `maven-compiler-plugin` に `annotationProcessorPaths` を明示（lombok → doma-processor の順）。
  - jacoco 0.8.8 → 0.8.16、spotbugs-maven-plugin 4.7.3.2 → 4.10.5.0（SpotBugs 4.10.5）、maven-pmd-plugin 3.20.0 → 3.28.0（PMD 本体は 7.16 以上へ上書き）、maven-checkstyle-plugin 3.2.1 → 3.6.0（Checkstyle 本体は、採用した版を実測して証跡に記録し、`checkstyle:check` が実行完了すること）。
  - clover-maven-plugin を撤去（pom の使用箇所は verify フェーズのみ。カバレッジは jacoco が担う）。
  - `pl.project13:git-commit-id-plugin` 4.9.10 → `io.github.git-commit-id:git-commit-id-maven-plugin` 10.0.1。`generateGitPropertiesFile` の出力を維持する。
- 合格条件: C1〜C3。加えて、新 git-commit-id が worktree と通常のクローンの両方で `-Dmaven.gitcommitid.skip=true` 無しにビルドできる。`git.properties` が生成される。`./mvnw clean package` が JAR を生成する。
- 止まる条件: 静的解析ツールのいずれかが Java 17 で実行できない。新プラグインが worktree で動かない。新しい解析器の高優先度の指摘がプロダクトコードの修正を要する場合。

**段階 ②: Spring Boot 3.5.16 ＋ Doma 3（Java 17）**
- 変更対象: `pom.xml`、`application.yml` / `application-prod.yml`、`AppConfig`（`RestTemplateBuilder.setConnectTimeout/setReadTimeout` → `connectTimeout()` / `readTimeout()`、1 箇所）、Doma 関連の import（DAO 18）。
  - Boot 親 3.1.0 → 3.5.16、Spring Cloud 2022.0.3 → 2025.0.x の最新、doma-spring-boot-starter 1.7.0 → 2.4.0、doma-core / doma-processor 2.53.2 → 3.15.0（版を明示して揃える）、spring-retry は版指定を維持して更新。
  - `management.endpoint.env.enabled` → `management.endpoint.env.access`（prod 1 箇所。`/actuator/env` が引き続き公開されないことを確認する）。
  - `logging.level.org.seasar.doma.jdbc.UtilLoggingJdbcLogger` は doma-spring-boot 2.4.0 以降の既定が SLF4J ロガーのため効かなくなる。ロガー名の変更か設定で SQL ログ量を現行並みに保つ。
  - `doma.dialect` は 2.4.0 以降で明示が必須（設定済み）。H2 は Boot 3.5 の管理版（2.3 系）になるため、dev の `MODE=MySQL` と `schema.sql`、Flyway 28 本の適用を確認する。
  - MariaDB 10.7.3 の Docker 検証（初回、手順 M）: Flyway 11.7.2・mysql-connector-j 9.7.0（Boot 3.5.16 の管理版。着手時に effective-pom で確定する）で 28 本を全適用する。
- 合格条件: C1〜C5。DAO テスト（`SystemEventDaoTest`、`DocumentDaoTest`）と `RecalculationSqlIntegrationTest` が通る。Docker の MariaDB 10.7.3 で全マイグレーションが適用され、Flyway が DB を MariaDB と判定し警告が出ない。
- 止まる条件: Doma の注釈処理で DAO 実装が生成されない。`ConfigAutowireable` が見つからない。テスト件数が減る。MariaDB 10.7.3 へのマイグレーション適用が失敗する。

**段階 ③: Java 25 への切替**
- 変更対象: `pom.xml`（`java.version` 17 → 25）、`.java-version`（現在 17。jenv 等が参照する。25 へ更新）、必要なら surefire の `argLine`（Mockito の動的エージェント警告対策。jacoco と併用する場合は `@{argLine}`）、静的解析ツールの版（Checkstyle 14 系へ、PMD 7.16 以上、SpotBugs のクラスファイル対応の確認）。
  - Lombok は Boot 管理版（1.18.46、Java 25 対応は 1.18.40 以上）。Mockito・Byte Buddy が Java 25 に未対応なら、Java 25 対応版へ上書きする。
  - Playwright 1.46.0 が Java 25 で動くか確認する（動かなければ上げ、基準画像の再確認を別コミットにする）。
- 合格条件: C1〜C5 を JDK 25 で満たす。`@SpringBootTest` 9 ファイルが通る。静的解析 4 種が Java 25 のクラスファイルに対して実行完了する。Mac の dev 起動が JDK 25 で成功する。Playwright タグのテスト（`MobileScreenshotRegressionTest` ほか）がローカルで通る。
- リスクの根拠: 過去に Java 25 で Lombok の注釈処理が失敗した記録がある（`docs/notes/T20260704-analysis-phaseA.md`、`T20260704-analysis-phaseB.md`。Java 25 では `CorporateViewModel` の getter が生成されず、無関係な `CorporateViewBean` がコンパイルエラーになった）。① の `annotationProcessorPaths` 明示と Lombok の版（1.18.40 以上）が効くことを ③ の最初に確かめる。
- 止まる条件: 版の上書きでは直らないテスト失敗。SpotBugs・JaCoCo・PMD がクラスファイルを読めない。Playwright が動かず上げても解決しない。

**段階 ④: RestClient への移行（JDK HttpClient）**
- 変更対象: main 5（`AppConfig` の Bean 3、`EdinetClient`、`EdinetCodeListClient`、`JsoupClient`、`EdinetResponseErrorHandler`）、test 5（`EdinetClientTest`、`EdinetCodeListClientTest`、`EdinetResponseErrorHandlerTest`、`JsoupClientTest`、`AppConfigTest`）、`pom.xml`（`okhttp` を main から外し test スコープへ。`mockwebserver` の test スコープは develop で対応済み〔077a98d6〕のため作業不要）。`AppConfigTest` は早送りで 42 行増えているため、④ では早送り後の内容（`retryJsoup` の `notRetryOn` を含む）を前提に書き換える。
  - 早送り後に増えた前提: `retryJsoup` は `FundanalyzerShortCircuitException`・`FundanalyzerRateLimiterException` を再試行しない。RestClient 移行後もこの挙動を T-RF で守る。
  - HTTP 実装は標準ライブラリの JDK HttpClient（`followRedirects(NEVER)`、接続先ごとの connect / read タイムアウト。EDINET 30 秒、codelist 60 秒、jsoup 15 秒を維持）。jsoup はリダイレクト追従と User-Agent 既定ヘッダを維持。
  - EDINET の 3xx は `defaultStatusHandler` で失敗にする。例外メッセージには現行どおり「クエリを除いた移転先」だけを含め、生の Location と本文は例外に持たせない（コミット 9b7110c3 の仕様）。
  - `org.jetbrains.annotations.NotNull`（3 ファイル）は OkHttp を外すと消えるため、`org.jspecify.annotations` かアノテーション削除に置換する。
  - spring-retry の `RetryTemplate` は変更しない。
  - `EdinetClient` の `HttpStatusCode.valueOf(NNN) == e.getStatusCode()` による `==` 比較（早送り後の数え直しで 7 箇所。調査の約 9 は概数）は、`HttpStatusCode` が参照等価に依存する書き方のため、RestClient 移行で例外の発生元が変わる際に `e.getStatusCode().value() == NNN`（または `equals`）へ直す。分岐の意味（400・403・404・500 の扱い）は変えず、T-RF の期待値で守る。
- 合格条件: C1〜C5 に加えて次のとおり。
  1. **リダイレクト非追従の専用テストが存在し、通る**。既存の次のテストが、本番の配線（`new AppConfig().restTemplateEdinet(properties())` 相当の本番 Bean 生成）を使ったまま RestClient 版に引き継がれ、同じ断言（移転先にクエリを含まない、`secret` を含まない、リクエスト数が追従せず試行回数どおり）で通る。
     - `EdinetClientTest` の `redirectAndContent#list_redirect`（301）
     - `EdinetClientTest` の `redirectAndContent#acquisition_redirect`（302。zip を保存しない）
     - `EdinetCodeListClientTest` の `download#rejectsRedirectWithoutFollowing`（301）
     - `EdinetResponseErrorHandlerTest` の `request#treatsRedirectAsErrorWithoutFollowingIt`（現行はテスト内の自前 `createRestTemplate()` を使う。ハンドラクラスを廃止するため、本番の RestClient Bean を使う形へ書き換える）
  2. 追加テスト（3.6 の T-RC 群）: 301・302・303・307・308 のすべてで追従しないこと。例外に生の Location と本文が残らないこと。
  3. 変更実験: ファクトリを一時的に「リダイレクト追従」にして上記テストが落ちることを確認し、その結果を証跡に残す（テストが実際に仕様を守れていることの確認）。
  4. `RecordFailurePredicate` の特性化テスト（3.6 の T-RF 群）が、移行前（RestTemplate）と移行後（RestClient）で同じ結果で通る。
  4-2. T-RC 6（接続拒否・タイムアウト時の例外メッセージとログに API キーが出ない）が通り、移行前の現状の記録と差が説明できる。
  5. `okhttp` が main の classpath に無い（`./mvnw dependency:tree` で確認）。
- 止まる条件: JDK HttpClient で EDINET のタイムアウト（特に read タイムアウトの意味の違い）や TLS の挙動が現行と同等にならない。RestClient が `RestClientResponseException` / `ResourceAccessException` と同じ型で失敗を返さず、`EdinetClient` の catch の意味が変わる。専用テストを変更実験で落とせない。

**段階 ⑤: Spring Boot 4.1.3**
- 変更対象: `pom.xml`、`application*.yml`（3）、main の約 8 ファイル、test の約 6 ファイル。着手時にまず Boot 4.1.3 の管理版を `help:effective-pom` で記録する。
  - starter: `spring-boot-starter-web` → `spring-boot-starter-webmvc`、`spring-boot-starter-aop` → `spring-boot-starter-aspectj`、`spring-boot-starter-flyway` を追加（`flyway-mysql` は残す）、テスト用に技術別の `-test` starter、`spring-boot-resttestclient`。starter 名・モジュール名は調査では推測を含むため、**着手時に 4.1.3 の公式文書と `help:effective-pom` で確定する**。
  - テストの `spring-boot-starter-test` にある `junit-vintage-engine` の除外指定（pom の `exclusions`）は、技術別の `-test` starter へ移す際に不要になるかを確かめて整理する（junit-vintage を使うテストは無いことを `grep -rn "org.junit.Test" src/test` で確認）。
  - Jackson 3: `AnalysisPresenter`、`IndexPresenter` と各テスト（計 4 ファイル）で `ObjectMapper` の import 変更、`JsonProcessingException`（検査例外）→ `JacksonException`（非検査）。パッケージ名・例外名は **着手時に 4.1.3 の公式文書で確定する**。アノテーション（`@JsonCreator` ほか）はパッケージ不変のため変更なし。
  - Security 7: `DevSecurityConfig` の `AntPathRequestMatcher` → `PathPatternRequestMatcher`（1 箇所。着手時に 4.1.3 の公式文書で確定する）。`FundanalyzerApplication` の `UserDetailsServiceAutoConfiguration` 除外（develop の eb9ccbc7）が Boot 4 でもクラス名・パッケージ変更なく効くことを確かめる。
  - 自動構成の移動（クラス名・パッケージは着手時に 4.1.3 の公式文書で確定する）: `CacheConfig` の `CacheProperties`、`FlywayConfig` の `FlywayMigrationStrategy`、テストの `@AutoConfigureMockMvc`（2）と `TestRestTemplate`（1）の import。`FilterRegistrationBean` と H2 コンソールの自動構成の移動は未確認のため、コンパイルと起動で確かめる。
  - doma-spring-boot 3.0.0、doma-core / processor は 3.15.0 を明示。Spring Cloud 2025.1.5（`resilience4j-spring-boot4` へ直接寄せる案を代替とする）。thymeleaf-layout-dialect 4.0.1。
  - tracing: `management.tracing.enabled: false` の無効運用で、Zipkin と OTel exporter の依存は使われていない。不要なら削除し、必要ならそのまま残す（コンパイルと起動で判断）。
  - 一時的に `spring-boot-properties-migrator` を runtime に入れて起動し、無視されている設定がないか確認する（コミットしない）。
  - MariaDB 10.7.3 の Docker 検証（本検証、手順 M）: 4.1.3 の管理版 Flyway・mysql-connector-j で 28 本を全適用し、主要画面と DAO の一巡を行う。さらに往復検証として、「旧スタック → 新スタック → 旧スタック」を行う。**「旧スタック」は、本番で稼働している版の jar とする**（リリース時点で確認する。調査時点は v2.5.20。3.7 のロールバック先と同じ）。旧 jar で作った DB に新スタックを起動 → 新スタックで書き込んだ後に旧 jar を再起動し、Flyway の履歴表の互換と旧 jar の起動可否を確かめる。3.7 の「DB は復元しない」判断の根拠はこの往復検証である。
- 合格条件: C1〜C5。`SecurityConfigIntegrationTest` と `DevSecurityConfigTest` が通る（CSP・HSTS・フレームオプション・CSRF の挙動が不変）。起動ログに自動生成パスワード（`Using generated security password`）が出ない（develop の eb9ccbc7 で `UserDetailsServiceAutoConfiguration` を除外済み。Boot 4 / Security 7 でも除外が効いていること。`SecurityConfigIntegrationTest` の追加テストが通ること）。EDINET 応答のデシリアライズ試験が通る。MariaDB 10.7.3 でマイグレーション全適用・往復・主要画面・主要 DAO（登録・検索・更新・ページング・バッチ INSERT）が手順 M で通り、証跡が残る。`/actuator/env` が prod 設定で公開されない。
- 止まる条件: 段階 0 の結果と異なり DAO 実装が生成されない。Spring Cloud / Resilience4j が Boot 4.1.3 で自動構成されず、直接寄せる案でも解決しない。MariaDB 10.7.3 でマイグレーションが通らない、または往復で旧 JAR が起動しない（DB 側の対応が要るため）。Jackson 3 の既定値差で EDINET 応答の解釈が変わる。

**段階 ⑥: 仮想スレッド**
- 変更対象: `application.yml`（`spring.threads.virtual.enabled: true`）、`application-prod.yml`、`AppConfig`（`executor()` の置換）、`FundanalyzerApplication` と `AppConfig` に重複する `@EnableAsync` の整理（2 ファイル）、設定キー `app.config.executor.*`（yml 3 ファイル）、`AppConfigTest`。
  - 同時実行数の上限: 自前の `ThreadPoolTaskExecutor`（core 50 / queue 50 / max 500）を、`SimpleAsyncTaskExecutor`（仮想スレッド有効、`concurrencyLimit` = 50）に置換する。上限値は設定キーで外出しし、Hikari の最大プール 50 を超えない。`@Async` は 7 メソッド（戻り値はすべて void）で、並行数が 50 を超える運用は想定されない。
  - 注意: `concurrencyLimit` を超えると呼び出し側がブロックされる（現行のキューイング・拒否と挙動が異なる）。`@Async` の呼び出し元はスケジューラと管理操作に限られるため許容する。
  - 外部サイトへの秒間リクエスト数は Resilience4j の RateLimiter が制限するため増えない。Bulkhead は導入しない（依存・設計の追加を避ける）。
  - スケジューラ（`@Scheduled` 6 件、現行は単一スレッドで直列）は、仮想スレッド有効化で並行化しうる。直列実行が保たれることを確かめる。設定（`spring.task.scheduling.simple.concurrency-limit` 等）で保てない場合は、止まって相談する（二択。「並行化を許容する」判断を設計側で先取りしない）。
  - Tomcat のリクエスト処理も、仮想スレッド有効化でスレッド数の上限（既定 200）が外れる。同時リクエストが HikariCP の最大 50（`application-prod.yml`、`connection-timeout: 15000`）を超えるとコネクション待ちが起きうる。同時リクエスト（管理操作とバッチの重なり、画面の連続アクセス）でコネクション待ちのタイムアウトが出ないことを確かめる。出る場合は、止まって相談する（Tomcat 側の同時実行の上限を設ける、プールを広げる、のいずれか）。
  - `parallelStream` 6 箇所（5 ファイル。早送り後に数え直した値。検証担当の数えは 7 で、着手時に `grep -rn parallelStream src/main` で再測定して確定する）は ForkJoin の commonPool で動くため対象外（変更しない）。
  - 先に現行実装に対する特性化テスト（`@Async` の実行スレッド名と同時実行数）を書いて通し、置換後に期待値を仮想スレッド向けに更新する。現行で `executor` Bean が `@Async` の既定として使われているかの確認も兼ねる。
- 合格条件: C1〜C5。`@Async` メソッドが仮想スレッド（`Thread.currentThread().isVirtual()`）で実行される。同時実行数が上限を超えない。スケジューラ 2 本以上が同時刻に起動しても直列に実行される（現行は全 6 件が毎時 0 分起動のため重なる）。同時リクエストを基準の接続数（Hikari 最大 50）を超える並びで送っても、コネクション待ちのタイムアウト（`Connection is not available`）がログに出ない。dev 起動で管理操作（更新系）が従来どおり完了する。
- 止まる条件: 上限を保てない。スケジューラの直列性を設定で保てない。同時リクエストでコネクション待ちのタイムアウトが出る。RateLimiter 待機超過の例外が有意に増える。

**段階 ⑦: record 化**
- 方針:
  - 対象は Lombok 使用 37 ファイルのうち record に素直に移せるもの（約 30 型の見込み。着手時に再測定して一覧化する）。record は既に main 50 ファイルにあり（早送り後に数え直した値）、Doma エンティティの record も 4 つ（`IndustryEntity`、`PlSubjectEntity`、`ViewFilterSettingEntity`、`EdinetListViewBean`）あるため、書き方の先行例とする。
  - **Optional を返す getter**: record のコンポーネントは null 許容の素の型とし、`public Optional<X> getFoo()` を record 本体に明示的に残す（Optional 返却の getter は 126 件あり、名前を変えると呼び出し元の修正が広範囲に及ぶため）。Doma は record のコンポーネントを見るため、追加メソッドは影響しない（段階 0 と ⑦-b で確認する）。
  - **それ以外の getter**: `getCode()` → `code()` へ機械的に書き換える（コンパイラの指摘に従い、型ごとのバッチで実施）。
  - **Thymeleaf**: record 型は常にメソッド呼び出し形式（`${x.foo()}`、既存の 9 箇所と同じ）で参照し、プロパティ形式（`${x.foo}`）は使わない。SpEL が record アクセサをプロパティとして解決するかは未確認のため、この形式に統一したうえで MockMvc のレンダリングテストで全画面を確認する。
  - **record にしない型（明示的に残す）**: `EdinetCsvResultBean`（OpenCSV が引数なしコンストラクタと setter を要求）、`Subject` を継承する `BsSubject` / `PlSubject` / `BsSubjectEntity`（継承）、enum `Flag`。setter の呼び出しが残る可変の DTO（`CorporateViewModel`、`FinancialStatementInputData`、`EdinetDocument` など）は、setter 利用の有無を調べ、無いものだけ record 化する。残す型はこの一覧に理由を記録する。
  - Lombok の依存は、残る使用箇所がゼロになった場合のみ削除する（ゼロにすること自体は目的にしない）。
- ⑦-a: 値オブジェクト・画面 DTO・クライアント DTO（`EdinetResponse` 系 3 件。Jackson 3 は ⑤ で確認済み）・`@ConfigurationProperties`（`AnalysisCoefficient`、`RestClientProperties`。コンストラクタバインドを確認）。1 バッチは 5 ファイル以内と呼び出し元・テストの修正。合格条件: C1〜C5 とレンダリングテスト。
- ⑦-b: エンティティ試作（Boot 4.1.3 ＋ Doma 3 の移行が済んでから）。候補は `SystemEventEntity`（IDENTITY 生成キー、登録・更新あり）と `ValuationEntity`（係数再計算 SQL あり）で、着手時に Optional getter の有無などを見て確定する。着手前の前提として既存の record エンティティ 4 件の DAO テストが新スタックで通ること。合格条件: 試作 2 件で登録（生成キーと `Result<E>` の値）・検索・更新の DAO テストと `RecalculationSqlIntegrationTest` が通る。**止まる条件: 1 つでも成立しない場合は、全件移行に進まずユーザーに相談する。**
- ⑦-c: 残りのエンティティ全件（master → view → transaction の順、1 バッチ 3〜5 ファイル、`DocumentEntity` の `@Builder` は最後）。⑦-b の成立を確認したうえで、独立したコミットとして行う。合格条件: C1〜C5。全 DAO テストが通る。

**段階 ⑧: フロントエンド全更新**
- 変更対象: `src/main/frontend/package.json` と lock、`styles/main.css`、`tailwind.config.js`（削除）、`postcss.config.js`（削除。`postcss` と `autoprefixer` も外す）、`src/main/resources/templates/` 配下（`th:class` / `th:classappend` を含む）、`pom.xml`（`node.version` を v26.13.1、`npm.version` を 11.20.0、frontend-maven-plugin 2.0.2）、Java 側で組み立てるクラス名（`badgeClass()` など）。
  - Node 20.18.0 → 26.13.1、Tailwind 3.4 → 4.3.5（`@tailwindcss/cli`）、esbuild 0.25 → 0.28.2、htmx 2.0.11、Alpine 3.17.5、Chart.js 4.6.2、lucide 0.395 → 1.82.0（使用 42 アイコンはすべて存在することを確認済み）、`@tailwindcss/forms` と litepicker は現行のまま。
  - 移行手順: 公式の `@tailwindcss/upgrade` をクリーンな状態で実行し、取りこぼしを grep で点検する（`th:classappend` 内の文字列リテラルと Java 側のクラス名は自動変換されない可能性がある）。`main.css` に `@import "tailwindcss"`、`@custom-variant dark (&:where(.dark, .dark *))`（dark: は 858 件。忘れると OS 設定追従に変わる）、`@plugin "@tailwindcss/forms"`、`@theme { --breakpoint-xs: 375px; }`、`@source`（テンプレートが `src/main/frontend` の外にあるため必須）、および互換 CSS（border の既定色を gray-200 に戻す、ボタンの cursor を pointer に戻す）を置く。`border` 色指定なしが 138 要素、`shadow` / `rounded` の改名が約 120 箇所、ボタン 69 件が該当する。
  - 見た目は変えない方針で移行する。hover は Tailwind 4 の既定（ホバー可能な端末のみ）に従う。モバイルでタップ時の hover 表示が出なくなる点は許容する変更として扱う。
  - CSP は変更しない（Alpine は標準ビルド維持、Tailwind の出力は外部 CSS）。
- 合格条件: C1〜C5。更新前に `MobileScreenshotRegressionTest`（4 画面 × desktop・mobile の 8 件）が通ることを記録してから着手する。更新後は**基準画像を更新せずに**差分比率 2% 以内で通る。`/v3/analysis` は基準画像が無いため、更新前のコミットで基準を追加してから比較する。静止画で検知できない回帰を守るため、ボタンの `cursor`（pointer）とダークモード切替時の背景色を `getComputedStyle` で確かめるテストを追加する。5 画面を light / dark × desktop / mobile で手動確認する。`SecurityConfigIntegrationTest` が通る。
- 止まる条件: 差分比率 2% を超える差が意図せず残る（基準画像を更新する場合は差分画像を人が確認し、別コミットにする）。lucide 1.x の `createIcons` が現行の使い方で動かない。Node 26 または frontend-maven-plugin 2.x でビルドできない。

**段階 ⑨: CI/CD・配布スクリプト・文書**
- 変更対象: `.github/workflows/pipeline.yml`（Java 25、ステップ名、`actions/checkout` v7、`actions/setup-java` v6、`actions/upload-artifact` v7）、`pipeline/Jenkinsfile-ci-prod.groovy`・`Jenkinsfile-cd-prod.groovy`・`Jenkinsfile-dev.groovy`（削除）、`release/tool/release-for-jenkins.bat`（削除。CP932＋CRLF のファイル）、`release/env.example`（Jenkins への言及を削除。UTF-8）、`release/start.bat`（確認が主で、変更が要る場合のみ）、文書（3.5）。
  - `release/start.bat` は CP932＋CRLF。Write / Edit ツールは UTF-8 で書くため日本語コメントを壊す。変更が必要な場合は `iconv` で UTF-8 に変換して編集し、CP932 に戻す。編集後に `file` と `iconv -f CP932` で再確認し、CRLF を維持し、意図した行だけが変わっていることをバイト単位の差分で確かめる。
  - リポジトリの `start.bat` と本番サーバの `C:\fundanalyzer\bin\start.bat` の差分（Elastic APM エージェントが本番では外されている点など）を、サーバへ読み取り専用でアクセスして確認し、どちらに揃えるかを決める。
  - `.github/workflows/pipeline.yml` の action 更新は、self-hosted runner のバージョンが要件を満たすことを確認してから行う（要件は未確認）。
- 合格条件: `pipeline.yml` が YAML として妥当で、CI ジョブ相当（`./mvnw clean test -DexcludedGroups=playwright`）をローカルの JDK 25 で再現して通る。実機の CI は、リリース前の「CI のみ」実行（3.7 の 6(b)。`version` 空欄で `workflow_dispatch`）で確かめる（ブランチの push では動かないため、⑨ の時点では YAML の妥当性とローカル再現までを合格条件とし、実機確認はリリース承認時の事前条件とする）。リポジトリ内に Jenkins への言及が残らない（`grep -rniE jenkins` で履歴文書 `docs/notes/*`、`CHANGELOG.md`、ADR の履歴行を除いてゼロ）。`release/start.bat` を変更した場合は文字コードと改行が保たれている。
- 止まる条件: runner が action の新版に対応していない。`start.bat` の JVM 引数が Java 25 で起動できない。

#### 3.3 影響範囲分析とインフラ影響チェック

**参照層（該当）**: 変更属性はシンボル参照の変更。
| 対象 | 範囲 | 検出方法 |
|---|---|---|
| Lombok 値クラス・Doma エンティティの record 化 | getter 呼び出し（main 約 540、test 約 880 の粗い件数）、Thymeleaf 8 テンプレート、`of(...)` ファクトリ約 20 ファイル | コンパイル、MockMvc のレンダリングテスト、テンプレートの grep |
| RestTemplate → RestClient | main 5、test 5。例外の型 | 既存の特性化テスト、`dependency:tree` |
| Jackson 3 / Security 7 / 自動構成の移動 | main 約 8、test 約 6 | コンパイル、`SecurityConfigIntegrationTest` |
| Doma 3 | DAO 18、SQL 63、`@Entity` 19 | DAO テスト、`RecalculationSqlIntegrationTest` |
| Tailwind クラス名の改名 | テンプレート（`border` 146、`shadow` 約 46、`rounded` 79、`outline-none` 1 ほか）と Java 側のクラス名 | 公式アップグレードツール、grep、Playwright |
| Spring 設定キーの改名 | `application*.yml` 3 ファイル | properties-migrator（一時）、起動確認 |

**状態層（該当なし）**: ステータス値・状態遷移の変更はない。非同期実行とスケジューラの並行度の変化は状態遷移ではなく、インフラ影響 D とテスト設計（T-VT 群）で扱う。

**データ層（該当なし）**: スキーマ・既存データの意味は変えない。新しい Flyway マイグレーションは追加しない。Flyway 9 系から 12 系への更新で履歴表の互換が崩れないことは、インフラ影響 C のとおり Docker の往復検証で確認する。

**インフラ影響チェック（infra-impact-checklist.md、A〜J）**
| カテゴリ | 判定 | 内容 |
|---|---|---|
| A 処理時間・タイムアウト | 該当 | HTTP クライアントが変わるため、EDINET 30 秒 / codelist 60 秒 / jsoup 15 秒のタイムアウトを維持する。read タイムアウトの意味の差は ④ のテスト（本文を細切れに返す応答）で確認。バッチの所要時間は変わらない見込みで、dev の一巡で確認 |
| B 外部サービス連携 | 該当 | 新規の外部サービスはない。既存 6 サイトの呼び出し回数は RateLimiter で不変。リダイレクト非追従・TLS・User-Agent の挙動を維持（④）。開発時のみ Docker Hub から MariaDB イメージを取得する |
| C データストア・スキーマ移行 | 該当 | スキーマ変更はないが、Flyway・Connector/J の版が上がる。② と ⑤ で MariaDB 10.7.3 の Docker に既存 28 本を全適用し、旧→新→旧の往復で履歴表の互換と切り戻しを確認。本番はバックアップを取得（リリース承認時に手順を確定） |
| D バッチ・非同期処理 | 該当 | `@Async` の実行器を置換（⑥）、`@Scheduled` 6 件の直列性を維持（保てなければ止まって相談）。仮想スレッドで Tomcat のリクエスト処理も上限が外れ、HikariCP の最大 50 と競合しうるため、同時リクエストでコネクション待ちのタイムアウトが出ないことを確認。T-VT 群で確認 |
| E リソース | 該当 | Java 25 の JVM 引数（`-Xms1g -Xmx1g`、G1、Metaspace 256m）は維持。空きメモリ約 2.6GB の本番で、起動後のヒープ・ネイティブ使用量を dev で記録して比較。仮想スレッドの同時実行上限は 50 |
| F 可用性・障害許容 | 該当 | 単一サービスで、切替中は停止する。ロールバックは JDK・`start.bat`・JAR・DB を一組で戻す（3.7）。サーバ上の他の Java サービスへの影響は事前の洗い出しで確認 |
| G セキュリティ・認証認可 | 該当 | Security 7 化でヘッダ（CSP・HSTS・フレームオプション）と CSRF が不変であることをテストで確認。prod の `management.endpoint.env` 設定の改名で公開されないことを確認。依存ライブラリの更新で既知脆弱性が減る。シークレットは変更なし |
| H 監視・ロギング・アラート | 該当 | Micrometer・Prometheus の指標名の差（クライアント 1.x 化）を実走で記録。Doma の SQL ログの出力経路が SLF4J に変わる（②）。log4j2-ecs-layout の互換は dev 起動のログ形式で確認。ヘルスの liveness / readiness は既定有効になる |
| I デプロイ・リリース | 該当 | 本番の JDK 切替、`start.bat`、runner の環境変数、JAR。デプロイ順序とロールバックは 3.7。`pipeline.yml` の自動ロールバックは JAR のみで、JDK 切替後は旧 JAR が動かないため手動手順が要る |
| J 互換性・依存関係 | 該当 | 依存の全面更新。J.1（新規追加）: Boot 管理の starter 群（webmvc、aspectj、flyway、テスト用）、`git-commit-id-maven-plugin`（groupId 変更）、`@tailwindcss/cli`、新規の外部ライブラリは追加しない（JDK HttpClient は標準ライブラリ）。採否・代替の比較は ADR-002 に記載する |

#### 3.4 三本柱の差分

**テスト戦略**（既存方針に追加する点）
- 採用: 既存の単体・DAO・結合（`@SpringBootTest`）・MockMvc・Playwright に加え、移行の特性化テスト（現行動作を固定してから置換する）を採用する。Docker の MariaDB 10.7.3 による互換検証、変更実験（仕様を壊して専用テストが落ちることの確認）、エビデンス付き UAT を採用する。
- 採用しない: 負荷テスト・性能試験（個人用の単一利用者で、仮想スレッドの上限設計とメモリの実測記録で代える）。Playwright の CI 組み込み（従来どおり CI から除外し、ローカルで実行する）。

**セキュリティ方針**
- 依存ライブラリ: 更新により既知脆弱性を解消する方向。新規の外部ライブラリは追加しない。
- 機密情報: 変更なし。EDINET の API キーが例外メッセージ・ログに出ない仕様（Location のクエリ除去）を RestClient 移行後も維持し、テストで確認する。キーは URL クエリで渡るため、3xx だけでなく接続拒否・タイムアウト時の例外メッセージとログにも出ないことを T-RC 6 で確認し、移行前の現状も同じ観点で記録して比べる。Docker の MariaDB の認証情報は手元の使い捨てで、リポジトリにコミットしない。
- 認証認可: アプリ層は従来どおり認証なし（ネットワーク境界に委ねる）。CSP・CSRF・セキュリティヘッダは維持。
- エラー処理: prod で `/actuator/env` を公開しない設定を新しいプロパティ名で維持。
- 手順上の安全: `spring-boot-properties-migrator` は検証用で、コミットしない。

**ドキュメント計画**: 3.5 のとおり。

#### 3.5 設計ドキュメント更新
- 新規: `docs/adr/ADR-002`（スタック更新方針。到達点、4.2 を見送り後続タスクとする判断、HTTP クライアントに JDK HttpClient を選ぶ理由、record 化の方針）。Gate 1 通過と同時に起票する。
- 更新（⑨ で実施）: `CLAUDE.md`（Java 25、Spring Boot 4.1.3、Tailwind 4、Mac の JAVA_HOME、CI の記述（Jenkins → GitHub Actions）、実在しない `release/config/application-prod.yml` と Selenium の記述の整理）、`README.md`、`CONTRIBUTING.md`（Java 版、CI 節）、`docs/adr/ADR-001-screen-renewal-stack.md`（Jenkins の現状記述を GitHub Actions に。履歴行は残す）、`release/env.example`、`CHANGELOG.md`（リリース時に追記。版番号はリリース承認時に決める）。
- 更新しない: `docs/notes/*`（履歴）、`develop/document/*.drawio`（Java・Node・CI のバージョン記述がないことを確認済み）。
- 文書の記述規約: 陳腐化する記載（時制表現・進捗・個別タスクへの言及）を書かない。

#### 3.6 テスト設計と完了条件

**テストケース（自然言語）**

既存テストで守れる範囲:
- DAO・SQL: `SystemEventDaoTest`、`DocumentDaoTest`、`RecalculationSqlIntegrationTest` が登録・検索・更新と再計算 SQL を守る（Doma 3・record 化の確認に使う）。
- EDINET のリダイレクト非追従・クエリ除去・zip 以外の応答: `EdinetClientTest`、`EdinetCodeListClientTest`、`EdinetResponseErrorHandlerTest`（④ の合格条件に列挙）。
- jsoup の User-Agent 既定ヘッダ: `AppConfigTest`（`restTemplateJsoup_setsUserAgentHeader` と空欄時の非設定）。
- Security・CSP: `SecurityConfigIntegrationTest`、`DevSecurityConfigTest`。画面のレンダリング: `IndexSystemEventRenderingTest` ほか。
- 画面の回帰: `MobileScreenshotRegressionTest`（4 画面 × 2 viewport、2% 閾値）、`Phase8ScreenSnapshotTest`。

新たに足すテスト:
- T-RC（RestClient、④）
  1. EDINET の list・acquisition・コード一覧で、301・302・303・307・308 のいずれも追従せず失敗にする（サーバのリクエスト数が試行回数どおりで、移転先は追従されない）。
  2. 3xx の失敗例外のメッセージ・ヘッダ・本文のどこにも、生の Location のクエリ（API キー）が残らない。
  3. EDINET・codelist・jsoup のタイムアウトが、接続先ごとの値で効く。本文を細切れに返す応答で read タイムアウトの意味が現行と同じ（長い zip のダウンロードが全体時間で打ち切られない）。
  4. jsoup は 3xx を追従し、User-Agent を付ける。
  5. zip・CSV のダウンロードがストリームとして保存され、失敗時にファイルが残らず、接続が閉じられる。
  6. **API キーの漏えい（3xx 以外）**: EDINET の API キーは URL のクエリ（`Subscription-Key={subscriptionKey}`、`EdinetClient` の list・acquisition）で渡る。RestClient＋JDK HttpClient へ移すと、接続拒否・タイムアウト時の例外メッセージに URL が含まれ得る。接続拒否（接続先ポートを閉じる）・read タイムアウト（応答を返さないサーバ）・connect タイムアウトの各ケースで、投げられる例外のメッセージ・原因（cause）・スタックトレース・ログ出力（`EdinetClient` が出す WARN/ERROR とシステムイベント）のどこにも API キーが出ない。**移行前（RestTemplate）の現状も同じ観点で先に記録**し（キーが出ていれば現状の問題として別扱いで報告）、移行後と差を比べる。キーが出る場合は例外変換時に URL をマスクして直し、同じテストで守る。
- T-RF（Resilience4j の失敗判定、④。移行前の RestTemplate で書いて通してから置換し、移行後も同じ期待値で通す）
  1. 200 成功・404・401・500・接続拒否・read タイムアウト・Content-Type 不正・3xx の各ケースで、EdinetClient / EdinetCodeListClient / JsoupClient が投げる例外の型（`FundanalyzerRestClientException` ほか）が変わらない。
  2. 同じケースで、サーキットブレーカーが失敗として記録するか（`getNumberOfFailedCalls`）が変わらない。`RecordFailurePredicate` が元の例外の型の変化で意味を変えていないことの確認。
  3. 同じケースで、`RetryTemplate` の試行回数（サーバのリクエスト数）が変わらない。
- T-VT（仮想スレッド、⑥）: `@Async` メソッドが仮想スレッドで実行される。同時実行数が上限 50 を超えない。上限超過時に呼び出し側が待機し、処理が失われない。スケジューラ複数本が同時刻でも直列に実行される。同時リクエストでコネクション待ちのタイムアウトが出ない。`AppConfigTest` の実行器の検証が新設定に合う。
- T-RT（record、⑦）: 全 DAO の登録（生成キーと `Result<E>`）・検索・更新が record で通る。record 化した型を参照する全テンプレートを MockMvc でレンダリングし、式が解決される（プロパティ形式の参照が残っていない）。`of(...)` の変換ロジックと Optional 返却 getter が従来と同じ値を返す。EDINET 応答の JSON が record の `Results` ほかに読み込める。`@ConfigurationProperties` の record がバインドされる。
- T-FE（フロントエンド、⑧）: `/v3/analysis` の基準画像比較を追加（更新前のコミットで作成）。ボタンの `cursor` が pointer。ダークモード切替でダーク用の背景色になる。
- T-DB（互換、②・⑤）: Docker の MariaDB 10.7.3 に 28 本を全適用し、検出された DB 名と警告の有無を記録。旧 JAR で作った DB に新スタックを起動し、旧 JAR を再度起動する往復。
- T-SC（互換、⑤）: Jackson 3 で `AnalysisPresenter` / `IndexPresenter` が画面埋め込み用 JSON を生成できる。`/actuator/env` が prod で公開されない。

**Playwright の基準画像を Tailwind 4 でどう扱うか**: 基準画像は更新しない。更新前に現行の基準で全件が通ることを記録し、⑧ では見た目を変えない移行（改名の追従と互換 CSS）を行って、既存の基準のまま 2% 以内で通ることを合格条件にする。通らない差分は `target/playwright-snapshots/diff-*` の差分画像を人が確認し、意図した変更だけを別コミットで基準更新する（Gate 2 で差分画像を提示する）。静止画で検知できない cursor・hover は T-FE のテストと手動確認で守る。dev の seed 日付は 2027-01 中旬以降に一覧の絞り込みから外れるため、画面確認の段階（⑧ と UAT）はそれより前に完了させる。

**手動の画面確認項目**（dev 起動、light / dark × desktop / mobile）
1. `/v3/index`（会社一覧 4 タブ、直近システムイベント、チャート、アクションメニュー）
2. `/v3/corporate?code=9001`（Chart.js、ツールチップ、前後ナビ、アイコン）
3. `/v3/edinet-list` と `/v3/edinet-list-detail?submitDate=2026-03-25`
4. `/v3/analysis`（バックテスト、チャート）
5. 共通: サイドバーの開閉、ダークモード切替、htmx の部分更新、スマホ幅のカード表示、ボタンの cursor

**完了条件**
- 機能要件:
  1. 到達点の版（Java 25、Spring Boot 4.1.3、Spring Cloud 2025.1.5、Doma 3、Tailwind 4、Node 26 ほか）で、アプリの全機能が従来どおり動く。
  2. RestClient（JDK HttpClient）、仮想スレッド（同時実行上限の明示）、record 化（エンティティ全件を含む。ただし ⑦ の「record にしない型」を除く）が反映されている。ただしエンティティの試作が成立しない場合は、ユーザーの判断に従う。
  3. CI/CD が Java 25 で動く定義になり、Jenkins 関連ファイルが削除されている。
  4. 本番リリースのための手順書（バックアップ、ロールバック、スモーク確認項目）が揃い、別途承認を得られる状態になっている。
- テスト要件:
  1. 各段階で全件成功かつ件数が基準件数（1.2）以上。
  2. 該当する静的解析が実行完了する。
  3. 3.6 のテストケース（T-RC、T-RF、T-VT、T-RT、T-FE、T-DB、T-SC）が実装され通る。
  4. MariaDB 10.7.3 の Docker 検証が通る。
  5. dev 起動での画面確認と、段階ごとの証跡を 1 本にまとめたエビデンス付き UAT 報告書（HTML）がある。
- ドキュメント要件: 3.5 の更新がすべて済んでいる。ADR-002 が起票されている。
- **スコープ外**:
  - MariaDB 本体の更新（10.7.3 のまま）。
  - Spring Boot 4.2 以降への更新。4.1 のサポート終了前に 4.2 へ上げる作業を後続タスクとして扱う（4.1 の期限は二次情報に基づき、公式の表と 4.1 → 4.2 の移行内容は未確認）。
  - `parallelStream` の仮想スレッド化、Bulkhead の導入、spring-retry の Framework 7 組み込み retry への置換。
  - `EdinetCsvResultBean`・`Subject` 継承系・enum `Flag` の record 化。
  - htmx 4、Alpine の CSP ビルドへの切替、CSP の変更。
  - 画面の新規機能・仕様変更、業務ロジックの変更。
  - 本番リリースと本番での動作確認（Gate 2 合格後に別途承認を得て実施する）。

#### 3.7 本番リリースの概略手順とロールバック（詳細はリリース前の承認時に確定する）
前提: Gate 2 合格。リリース前に、DB バックアップ・ロールバック手順・スモーク確認項目を示して別途承認を得る。
1. サーバ事前調査: nssm 管理のサービス、スケジュールタスク、PATH / JAVA_HOME を使う他のツールを洗い出し、Java 25 で困るものがあれば相談する。nssm のサービス環境と機械の環境変数のどちらが JAVA_HOME を持つか、runner のバージョン、`start.bat` の現物を確認する。JDK 25 の配布物（Corretto など）は承認時に決める。
2. 退避: DB の論理バックアップ、現行 JAR、`start.bat`、`release/env`、現在の JAVA_HOME / PATH の値を保存する（JDK 17 は削除せず併存させる）。
3. 切替（この前に、手順 6 の (a) 予行ビルドと (b) CI のみの実行を済ませる）: サービス停止 → JDK 25 を別ディレクトリに導入 → システム全体の JAVA_HOME / PATH を切替 → runner サービスを再起動（環境変数は再起動後に反映）→ リリースのワークフロー実行（ビルド・JAR 差し替え・起動・ヘルスチェック）。
4. スモーク確認: ヘルス、画面 5 種の表示、管理操作の 1 件、直近のバッチのログ、メモリ使用量、`/actuator/env` が公開されないこと。
5. ロールバック（JDK・`start.bat`・JAR・DB を一組で戻す）: サービス停止 → 旧 JAR・旧 `start.bat` を復元 → JAVA_HOME / PATH を JDK 17 に戻す → runner を再起動 → サービス起動。戻し先の旧 JAR は「本番で稼働している版の jar」（リリース時点で確認する。調査時点は v2.5.20）で、段階 ⑤ の往復検証の「旧スタック」と同一である。DB を復元しないのは、この往復検証（旧スタック → 新スタック → 旧スタック）で、旧 jar が新スタックの書き込み後の DB で起動できることを確認できている場合に限る。確認できていなければバックアップから復元する。
6. リリース失敗時の git 側の扱い。`.github/workflows/pipeline.yml` の release ジョブは、「Set release version」→「Merge release branch into main」→「Tag and push main」（main への push とタグの push）の**後**に「Build release artifact」（`mvnw.cmd clean package -DskipTests`）が走る。したがってビルドが失敗しても main とタグは既に remote に反映されている。develop の版上げ（`-SNAPSHOT` への更新）は「Health check」成功後の「Back-merge release into develop and bump version」でのみ行われ、スモーク失敗（ヘルスチェック失敗）時は自動ロールバックで JAR が戻るだけで、main・タグはそのまま残る。これを避けるため次を行う。
   - (a) リリースの前に、本番サーバ上（self-hosted runner と同じ JDK 25・同じ Maven Wrapper）で `mvnw.cmd clean package -DskipTests` の予行ビルドを行い、ビルドが通ることを確かめる（リリースのワークフローがビルドに到達する前に main とタグが確定するため）。
   - (b) リリース前に「CI のみ」を実行する。`pipeline.yml` の入力 `version` は空欄なら CI のみ（`if: inputs.version == ''` で `ci` ジョブが動き、`./mvnw clean test -DexcludedGroups=playwright` を `windows-latest` 上で実行）、値があれば release ジョブになる。したがって `workflow_dispatch` で version を空欄のまま、対象ブランチ（Gate 2 合格後のマージ済み develop）を指定して実行し、Java 25 の CI が通ることを確かめる。これが ⑨ の CI 定義を実機で検証できる唯一の手段である（ブランチ上の push では動かない）。
   - (c) スモーク失敗時の戻し方: JAR と JDK は手順 5 で戻す。git 側は、main を release マージ前のコミットへ戻し（`git push --force-with-lease origin <戻し先>:main` は破壊的操作のため、その時点でユーザーの承認を得て行う）、タグ `v<版>` を削除する（`git push origin :refs/tags/v<版>`）。develop は失敗時に版上げされていないため、pom が `-SNAPSHOT` のままであること（例: 2.5.23-SNAPSHOT）を確認する。戻さずに、不具合を直した上で同じ版で再実行する方法もある（ワークフローはタグの付け直しと `checkout -B` による再実行に対応している）。どちらを採るかは失敗の内容を見てユーザーが決める。
- 注意: ワークフローの自動ロールバックは JAR のみを戻す。JDK 25 へ切り替えた後は旧 JAR（Boot 3.1.0）を Java 25 で動かせない見込みのため、自動ロールバックは頼れず、上記の手動手順を用いる。`release/start.bat` を編集する場合は CP932＋CRLF を保つ（3.2 段階 ⑨）。

#### 3.8 調査結果のうち未確認の事項

| # | 未確認の事項 | 確かめる段階 | 手段 |
|---|---|---|---|
| 1 | Spring Boot 4.1 の OSS 期限（2027-07-31、二次情報）。spring.io 公式の表 | ⑨ の文書化、後続タスクの起票時 | 公式ページの再確認。取得できなければ未確認のまま後続タスクに記載 |
| 2 | Boot 4.1 → 4.2 の移行内容（本記録は小さな更新とは判断しない） | 後続タスク | 後続タスクで調査 |
| 3 | 4.1 での `RestTemplateBuilder` の扱い（4.2 の API 文書では非推奨・削除予定の記載があるが 4.1 は未確認） | ④ で RestClient へ移行済みのため設計上は不要。⑤ で確認 | ⑤ のコンパイル警告と API 文書 |
| 4 | doma-spring-boot 3.0.0 × Boot 4.1.3 × Doma 3.15.0 × Java 25 | 段階 0、⑤ | スパイク、DAO テスト |
| 5 | doma-spring-boot 2.4.0 × Boot 3.5.16 × Doma 3.15.0 の経路（1.7.0 → 2.4.0） | 段階 0 の脚 B、② | スパイク、DAO テスト |
| 6 | Doma の注釈処理の JDK 25 での動作、`ConfigAutowireable` の取得元、`Result<E>` と record、Doma 3 での Optional プロパティ | 段階 0、③、⑦-b | スパイク、DAO テスト |
| 7 | Boot 4.1.3 の管理版（Flyway、Connector/J、JUnit、Mockito ほか。調査は 4.2.0 の BOM を読んだ） | ⑤ 冒頭 | `help:effective-pom` |
| 8 | Spring Cloud 2025.1.5 × Boot 4.1.3、Resilience4j の Boot 4 自動構成 | ⑤ | 起動確認、サーキットブレーカー・RateLimiter の既存テスト |
| 9 | Boot 3.5.16 の Java 25 動作（Spring Framework 6.2、Mockito 5.17、Byte Buddy 1.17.8） | ③ | JDK 25 での全テスト |
| 10 | 静的解析の Java 25 対応: SpotBugs の最小版、Checkstyle 14 の実行に要る Java 版、PMD、Playwright 1.46、`sun_checks.xml` の互換 | ①、③ | 各ツールの実行 |
| 11 | Flyway 11.7.2 の MariaDB 判定（12.11.0 のソースのみ確認）、Connector/J と MariaDB 10.7.3 の接続、Flyway 履歴表の往復互換 | ②、⑤ | Docker の MariaDB 10.7.3 |
| 12 | JDK HttpClient の read タイムアウトの意味、HTTP/2、TLS の差。RestClient が返す例外の型 | ④ | T-RC・T-RF |
| 13 | 現行で `executor` Bean が `@Async` の既定になっているか。仮想スレッド化後のスケジューラの並行化と直列を保つ設定 | ⑥ | 特性化テスト |
| 14 | SpEL による record アクセサのプロパティ解決（Framework の修正は版が不明） | ⑦ | MockMvc のレンダリングテスト（メソッド形式に統一して回避） |
| 15 | `@ConfigurationProperties` の record バインド、Jackson 3 の既定値の差 | ⑤、⑦-a | テスト |
| 16 | Security 7 の移行ガイド（`web.html`）の取得失敗分、ヘッダ設定の名称変更 | ⑤ | `SecurityConfigIntegrationTest` |
| 17 | `management.tracing.enabled` の 4.x での扱い、Prometheus 指標名の差、`FilterRegistrationBean`・H2 コンソールの自動構成の移動 | ⑤ | 起動確認、メトリクス出力の比較 |
| 18 | Tailwind 4: `@source` の自動検出、公式ツールが `th:classappend` を変換するか、4.3 の対象ブラウザ下限、Java 側のクラス名 | ⑧ | 実走、grep、Playwright |
| 19 | lucide 1.x の `createIcons`、frontend-maven-plugin 2.x、Node 26 の Windows runner での動作 | ⑧、⑨ | ビルド、画面確認 |
| 20 | actions の新メジャー（checkout v7、setup-java v6、upload-artifact v7）の要件と runner のバージョン | ⑨ | runner の確認、CI 相当のローカル実行 |
| 21 | 本番サーバ: nssm の環境設定、他の Java 利用、Elastic APM の扱い、`start.bat` の現物とリポジトリの差、JDK 25 の配布物 | ⑨、リリース承認時 | サーバ事前調査（読み取り） |
| 22 | `release/start.bat` の `--logging.path` が Boot 3 以降で有効か、JVM 引数が Java 25 で有効か | ⑨ | 起動確認 |

#### 3.9 調査結果どうしの食い違い・補足
- 到達版: バックエンド版調査は Boot 4.2.0 を前提に管理版を読み、変更箇所の調査も 4.2 の非推奨を前提にしている。合意済みの 4.1.3 とは版が異なる（管理版と非推奨の状況は ⑤ で 4.1.3 について取り直す）。
- Spring Cloud: 版調査は 2026.0.0（Boot 4.2 用）、変更箇所調査は 2025.1（Boot 4.0 用）を挙げ、合意済みは 2025.1.5。Boot 4.1.3 との組み合わせは未確認（未確認 #8）。
- doma-spring-boot の 2 系: 変更箇所調査は 2.0.0、版調査は 2.4.0。2.4.0 を採る（ログの既定と dialect 必須の変更が付随する）。
- 例外の型: 新機能調査は「例外型が変わる」と書くが、コードは既に `RestClientResponseException` / `ResourceAccessException` / `UnknownContentTypeException` を catch している。RestClient が同じ型を返すかは未確認で、T-RF で確かめる。
- テンプレートの数: 8、9、24 とばらつく（フラグメントを含めた数え方の違い）。⑧ 着手時に再測定する。Lombok 使用ファイルは 37 で、依頼文の約 65 とは差がある（内訳不明。⑦ 着手時に再測定して一覧化する）。
- 新機能調査の対象ブランチは `feature/minkabu-resilience` で、本 worktree と一部の件数が異なる可能性がある。件数は各段階の着手時に再測定する。
- CLAUDE.md の記述と実態: Selenium は pom に無い、`release/config/application-prod.yml` は存在しない、CI は Jenkins ではなく GitHub Actions で静的解析を実行しない。⑨ で CLAUDE.md を直す。
- リポジトリの `release/start.bat` は Elastic APM エージェントを起動引数に持つが、本番ではこれが外されている。どちらに揃えるかは ⑨ で決める。
- 設計上どうしても決めきれていない点: JDK 25 の配布物、リリース版番号、`@Async` 上限値の最終値（50 を既定とし、実測で調整）、スケジューラの直列を保つ具体の設定名、record 試作に使う 2 つのエンティティ。いずれも該当段階の着手時に確定する。

#### 3.10 検証エージェントの指摘と反映先（2026-11-28）
| # | 重大度 | 指摘 | 反映先 |
|---|---|---|---|
| 1 | 重大 | 土台が古い（develop へ早送り） | 1.2、④ の変更対象、基準件数 |
| 2 | 重大 | 往復検証の旧 JAR とロールバック先の不整合 | ⑤、3.7 の手順 5 |
| 3 | 重大 | MariaDB 互換検証の手段 | 手順 M（3.1 の共通条件の後）、②、⑤ |
| 4 | 中 | リリース失敗時の git 側・予行ビルド・CI のみ | 3.7 の手順 6、⑨ |
| 5 | 中 | API キー漏えいの確認が 3xx のみ | T-RC 6、④、3.4 |
| 6 | 中 | 既定ユーザー自動生成の無効化 | ⑤ の合格条件 |
| 7 | 中 | 並行化の二択化、Hikari 競合 | ⑥、3.3 D |
| 8 | 中 | ⑨ の CI は実機でのみ検証可 | 3.7 の手順 6(b)、⑨ |
| 9 | 中 | `.java-version`、parallelStream、record の件数 | 1.2、③、⑥、⑦ |
| 10 | 中 | 推測の starter 名・例外名の確定 | ⑤ |
| 11 | 軽微 | 検証結果欄の更新 | 重点観点、本表 |
| 12 | 軽微 | Checkstyle の合格条件を測定可能に | ① |
| 13 | 軽微 | `HttpStatusCode` の `==` と junit-vintage 除外の割当 | ④、⑤ |
| 14 | 軽微 | ③ のリスクの根拠（過去の Java 25 失敗記録） | ③ |

### ステップ 4: 実行サイクル
未実施（Gate 1 通過後に開始する）。実装順序は 3.1 のとおり。各段階の最初に、その段階の特性化テストまたは失敗するテストを書く（TDD）。既存テストの変更は、④（RestTemplate 前提の部分）、⑥（実行器）、⑦（getter 名）、⑧（Playwright の追加）に限る。変更時は、変更前と同じ断言が保たれていることを計画担当が確認する。

### ステップ 5: 多軸検証
未実施（5 観点: コード品質 / テスト構造品質 / 機能完全性 / セキュリティ / ドキュメント整合性）。

### コミット・検証履歴
未実施。

</details>

---

## 添付ファイル参照（該当時のみ）
`T20261127-modernize-stack-attachments/` 配下に、段階ごとのテスト件数・起動ログ・スクリーンショット・差分画像・Docker の検証ログを置く（実装時に作成）。

## 差し戻し対応履歴（該当時のみ）
なし

## 更新履歴
| 日付 | 概要 |
|---|---|
| 2026-11-27 | 初版（Gate 1 依頼）。反証レビューを受け、4.1 のサポート期限と 4.1 → 4.2 の未確認事項・スコープ外、段階 0（先行検証）、RestClient 段階のリダイレクト非追従テストと失敗判定の観点を織り込み |
| 2026-11-28 | 作業ブランチを develop の f93cadaf（2.5.23-SNAPSHOT）へ早送りし、基準件数を 977 件へ更新。検証担当の指摘 14 件を反映（MariaDB 検証手順 M、往復検証の旧スタックの定義、リリース失敗時の git 側の扱い、API キー漏えいの確認拡張、仮想スレッドと Hikari の競合、既定ユーザー無効化の合格条件ほか） |
| 2026-11-28 | 段階 ④ の HTTP 実装を JDK HttpClient から Apache HttpClient 5 へ変更（承認者の決定）。JDK HttpClient の読み取りタイムアウトはリクエスト全体の時間に効き、受信が進んでいても設定値で打ち切られることを実測したため。無通信時間で測る従来の意味と設定値（EDINET 30 秒、コードリスト 60 秒、jsoup 15 秒）を保つ。根拠は `T20261127-modernize-stack-attachments/stage4.md` |
| 2026-11-28 | 段階 ①〜⑨ の実施結果を受けて Gate 2 の依頼内容を記入。設計からの変更（Spring Cloud を外し resilience4j-spring-boot4 を直接利用、`@Async` の上限 50 は新たに課す制限、lucide 1 のアイコン改訂に伴う基準画像の撮り直し、HTTP クライアントのプロキシ・Cookie・接続数の設定）は各段階の証跡（`T20261127-modernize-stack-attachments/stage*.md`）と ADR-002 に記録 |
