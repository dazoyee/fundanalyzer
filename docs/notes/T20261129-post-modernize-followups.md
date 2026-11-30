# T20261129 — スタック更新後のフォローアップ（文書整合・CI・seed・書類取得・zip 展開・画面応答・Dependabot）

## タスク要約（1 行）
スタック更新の Gate 2 で別タスクとした既存の問題と周辺の整備 7 項目（CONTRIBUTING の体系の是正、release ジョブの checkout 版、seed の固定日付、書類ダウンロードの途中失敗、zip 展開の Zip Slip、画面応答時間、Dependabot）を 1 ブランチ・項目ごとのコミットで直し、Gate 2 合格後に v2.6.1 として本番へ出す。

## Gate 進捗 早見表
| Gate | 状態 | 承認者 | 回答日 |
|---|---|---|---|
| Gate 1: 設計の承認 | 合格 | iori-oiso | 2026-11-29 |
| Gate 2: 最終確認   | 合格 | iori-oiso | 2026-11-29 |

## 影響範囲タイプ 早見
- 参照層: 該当（業種・科目を引く Specification の呼び出し構造、`FileOperator` / `EdinetClient` の書き込み手順、テストの設定上書き）
- 状態層: 該当（書類の `downloaded` / `decoded` の遷移に、解凍失敗・中断からの再試行経路を足すかを判断対象とする。D2）
- データ層: 該当なし（スキーマ変更・本番データの変更なし。D1 で案 A を選んだ場合のみ dev 専用の seed を更新する新しい dataset マイグレーションが加わり、本番の Flyway は dataset を読まない）
- インフラ影響: A・B・D・E・G・H・I・J が該当（詳細は 3.3）。C・F は該当なし

## 関連
- 着手日: 2026-11-29 / 完了日: - / 担当: AI エージェント（計画）、実装は Claude サブエージェント（worktree 上）
- ブランチ: `feature/post-modernize-followups`（worktree `fundanalyzer-modernize-stack`）
- 事前計画ドキュメント: なし（本 md が一次情報源）。設計材料の調査（7 項目のコード読解）は作業用で、要点は本 md の 3.1〜3.6 に転記してある
- 親タスク: [T20261127-modernize-stack](T20261127-modernize-stack.md)（その Gate 2 の「既存の問題を別タスクにしてよいか」で挙げた項目の受け皿）
- 関連文書: [ADR-002](../adr/ADR-002-stack-modernization.md)、[Gate 運用](../guideline/human-checkpoints.md)、[影響範囲分析](../guideline/impact-analysis.md)
- リリース: Gate 2 合格後に v2.6.1 として本番へ出す。リリース直前に別途承認を得る

---

## Gate 1: 設計の承認

### レビュアー向けサマリ
- **判断してほしいこと**: 7 項目の修正設計・テスト設計・完了条件・スコープ外を承認してよいか。あわせて、設計だけでは決められない次の 9 件を、推奨つきの選択肢から選んでほしい（詳細は下の「判断してほしい事項」）。
  - D1（seed の dev 画面からの消失への対処）、D2（解凍失敗・中断した書類の再試行経路）、D3（画面応答時間の合否基準）
  - D4（Dependabot のセキュリティ更新が main 向けになる件）、D5（Dependabot の PR で CI が動かない件）、D6（既存の `dependabot/*` ブランチ 7 本）
  - D7（Dependabot 設定の有効化時期）、D8（Spring Boot の minor 以上の更新を抑止するか）、D9（応答時間の修正で業種一覧の取得を別 Bean に分けるか、1 回取得して使い回すか）
- **重要な変更ポイント**:
  1. 画面応答（項目 6）: `@Cacheable` が同一クラス内の呼び出しで効かず、全社ループの中で `industry` テーブルを繰り返し SELECT していることが最有力の原因（コードで確認した事実。秒数・クエリ数は未計測）。業種一覧を 1 回だけ取得して使い回す形に直し、返す値は変えない。
  2. 書類取得（項目 4）: zip を一時ファイルへ書いて完了後にアトミックに移し、既存 zip を無検証で「取得済み」とする分岐を成り立つ形に直す。解凍も一時ディレクトリへ展開してから移す。
  3. Zip Slip（項目 5）: 展開先の外へ出るエントリを拒否する。入力元は EDINET（HTTPS）のみで緊急ではないが、書き出し処理の修正と同じ箇所なので本タスクで直す。
  4. 文書・CI・テスト（項目 1〜3a）: CONTRIBUTING の旧体系（6 ステップ・Gate 3）を 5 ステップ・Gate 1 / 2 へ、release ジョブの `actions/checkout` を v4 から v7 へ、Playwright テストの効いていない設定上書きを `view_filter_setting` の更新へ置き換える。
  5. Dependabot（項目 7）: `.github/dependabot.yml` を追加（maven、npm の `/src/main/frontend`、github-actions、target-branch は develop）。ただし target-branch を指定してもセキュリティ更新は main 向けになる。Dependabot の PR では CI が動かない。既存の `dependabot/*` ブランチが 7 本ある。D4〜D8 で承認者の決定を求める。
- **確認してほしい観点**:
  1. 確認した事実と、推測・未計測を区別して書いてある。特に項目 6 の件数と秒数、項目 4 の過去データの固定分の件数は未計測（3.8）。
  2. 本番で効くのは項目 2・4・5・6 で、検証の一部は本番でしか確かめられない（release ジョブ、実際の接続断、本番データ量での応答時間）。ローカルで確かめる範囲と、リリース時に確かめる範囲の線引きが妥当か。
  3. スコープ外（3.6）の線引き。

### 判断してほしい事項
各項目に推奨を付けた。承認者が別の選択肢を選ぶ場合は、Gate 1 のコメント欄に記入する。

**D1（項目 3b）dev の seed が日付の経過で画面から消える点への対処**
前提（確認した事実）: seed は `db/dataset/V1.0.1`〜`V1.0.4` に固定日付で入っている。dev の DB は H2 のメモリ DB（`application-dev.yml:11`）で、起動のたびに Flyway が全マイグレーションを適用する。本番の `spring.flyway.locations` は `classpath:db/migration` のみで、dataset を読まない。既存の Flyway ファイルは編集しない規約がある。`/v3/index` の一覧から外れる日は、四半期系の行が 2026-12-10、メイン系が 2027-01-19〜2027-02-04（根拠は 3.2 項目 3）。`/v3/analysis` のランキングは valuation_view の `target_date`（2026-04-30）が 90 日の除外窓を過ぎており、dev では空である。

| 案 | 内容 | 長所 | 短所 |
|---|---|---|---|
| A | 新しい dataset マイグレーション（`V1.0.5` 以降）で、seed の日付列を `CURRENT_DATE` 基準にずらす UPDATE を行う | 起動のたびに最新化され、dev の画面が常にデータ入りになる | 画面に出る日付が日々変わる。Playwright の基準画像（ピクセル一致 0.1%）は日付表示を含むため、固定する仕組み（テスト側で日付を固定する、またはテストでは本マイグレーションを除外する）を併せて入れる必要がある。ずらす列の洗い出し（`submit_date`、`target_date`、株価の日付など）が要る |
| B | dev の表示期間設定を広げる。`app.config.view.edinet-list.size` と `ranking-exclude-days` は `application-dev.yml` で大きくする。`view_filter_setting.corporate_size`（DB の値）は新しい dataset マイグレーションで UPDATE する | 日付は動かず、基準画像に影響しない。変更が設定値のみで小さい | `/v3/corporate` のチャートの `now - 30/90/180/365 日` の直書き窓（`CorporatePresenter`）は直らない（「全期間」は日付に依存しないので代替できる）。株価未更新アラートは常時出る |
| C | 何もしない（自然劣化を許容し、必要なときに画面の設定で `corporateSize` を広げる） | 変更なし | dev の画面確認ができなくなる日が来る |

**推奨: B。** 理由: 既存の基準画像と規約を保ち、変更が最小で、本番に影響しない。チャートの直書き窓は dev の確認用途では「全期間」で足りる。案 A は画面の見た目が日々変わるため、基準画像の運用ごと設計し直す必要があり、本タスクに入れるには重い。本番には、どの案でも適用されない。

**D2（項目 4）解凍に失敗した書類・解凍の途中で止まった書類を再試行する経路を入れるか**
前提（コードの机上追跡による。実行・再現はしていない）: `downloaded=DONE` になった後に解凍が失敗すると `decoded=ERROR`、解凍の途中でプロセスが止まると `decoded=NOT_YET` のまま残り、`downloadIfNeeded` も `scrapeFinancialStatementsIfDecoded` も動かない。状態を戻す処理は main の Java に見つからなかった（管理 API とスケジューラ側は未精査）。固定された書類の件数は DB を参照していないため未確認。

| 案 | 内容 | 長所 | 短所 |
|---|---|---|---|
| A | `decoded=NOT_YET` かつ `downloaded=DONE` の書類だけを自動で再解凍する（最終名の zip があれば解凍のみ、zip が無ければ `downloaded` を `NOT_YET` に戻して再取得）。`decoded=ERROR` は自動対象外とする | 中断で取り残された分が自然に救われる。壊れた zip が永久に失敗し続けて毎回再試行されることを避けられる | `ERROR` で固定された分（過去の固定分を含む）は救えない |
| B | A に加え `decoded=ERROR` も再試行対象にする。ただし試行回数に上限を設ける（例: 3 回） | 過去の固定分も救える | 上限の保持先（列の追加＝スキーマ変更、または再試行のたびに zip を削除して再取得して成否を見る）が要り、設計が重くなる |
| C | 経路を入れない（再発防止のみ。固定された書類は手作業で対処する） | 変更が最小 | 同じ症状が起きたとき、手作業が必要なまま |

**推奨: A。** 理由: 一時ファイル方式（3.2 項目 4）で「欠けた zip が最終名で残る」ことがなくなるため、`ERROR` は壊れた入力など恒久的な原因に絞られ、自動再試行の対象から外す根拠が立つ。固定された分の件数は、本番 DB を読み取りで確認したうえで、必要なら手作業か別タスクで扱う。

**D3（項目 6）画面応答時間の合否基準**
前提: 本番で `GET /v3/corporate` と `GET /v3/analysis` が各 約 20〜25 秒という報告値のみが根拠で、クエリ数・件数・秒数の見積もりはすべて机上で未計測。

| 案 | 内容 |
|---|---|
| A | 構造の基準のみを合否とする: テストで、全社ループの業種テーブルの SELECT が社数に依存せず 1 回以下であること。本番の秒数は報告のみ |
| B | A に加え、本番の `http.server.requests` で、キャッシュが空のときの `GET /v3/corporate`・`GET /v3/analysis` が報告値の半分以下（10 秒以内）であること。5 秒以内は目標とし、満たさない場合は計測値と次点の原因（3.2 項目 6）を報告して承認者が判断する |
| C | A に加え、`GET /v3/corporate` の p95 が 5 秒以内であること（厳格） |

**推奨: B。** 理由: A だけでは「実際に速くなったか」を確かめられず、C は未計測の数値に対して厳しすぎる（次点の原因が残る可能性がある）。修正前の本番値は読み取りで計測して比較に使う（計測手順は 3.2 項目 6）。

**D4（項目 7）target-branch を指定してもセキュリティ更新は既定ブランチ（main）向けになる制約**
（公式ドキュメントの記載。調査で確認した。）

| 案 | 内容 |
|---|---|
| A | 許容する。バージョン更新は develop 向け、セキュリティ更新は main 向けで出る。main 向けの PR は、マージせずに develop へ取り込む（cherry-pick するか、リリース時の main から develop へのバックマージで吸収する）運用にする |
| B | target-branch を付けず、すべて main 向けで運用する（PR の向きは揃うが、Git Flow の「作業は develop から派生し develop にマージする」に反する） |
| C | バージョン更新は Dependabot を使わず、セキュリティ更新のみ（設定ファイルを置かない運用を続ける） |

**推奨: A。** 理由: Git Flow を保ったまま版更新を develop に集められる。main 向けのセキュリティ更新 PR の取り込み手順を CONTRIBUTING に書く（3.5）。

**D5（項目 7）Dependabot の PR では CI が動かない点**
前提（確認した事実）: `pipeline.yml` は `on: workflow_dispatch` のみで、`pull_request` トリガーが無い。

| 案 | 内容 |
|---|---|
| A | `pipeline.yml` に `pull_request` トリガーを足し、PR で `ci` ジョブだけを動かす（`release` ジョブは `inputs.version` が空では動かない条件を持つ） |
| B | トリガーは足さない。Dependabot の PR は、マージ前に対象ブランチを指定した手動の「CI のみ」実行で確かめる運用にする |
| C | 別タスクとして切り出す（本タスクでは `dependabot.yml` のみ） |

**推奨: B（A は別タスクとして起票）。** 理由: `pipeline.yml` の発火条件の変更は release の安全性（意図しない実行）に関わるため、承認と検証を独立させる方がよい。本タスクの完了条件には、PR の確認手順を CONTRIBUTING に書くことを含める。Playwright テストは CI から除外されているため、フロントエンドの更新 PR の見た目の崩れは CI の成功では検知できない点も、同じ箇所に書く。

**D6（項目 7）既存の `dependabot/*` ブランチ 7 本（maven 1、npm 6）の扱い**
前提: 一覧は `git branch -r` による（fetch はしていない）。向き先ブランチと各 PR の状態は未確認。

| 案 | 内容 |
|---|---|
| A | 設定の有効化後に、既存のブランチ（と PR があれば PR）をクローズし、Dependabot に develop 向けで作り直させる |
| B | 1 本ずつ内容を確認し、必要なものを develop へ取り込んでからクローズする |
| C | そのまま放置する |

**推奨: A。** 理由: main 向けで作られた古い PR は develop に取り込めず、Git Flow と食い違う。クローズ・再作成は GitHub 上の操作で、リポジトリのブランチ削除の権限が要るため、実行は承認者の指示で行う（本タスクの実装範囲には含めず、手順を文書にする）。

**D7（項目 7）Dependabot 設定の有効化時期**
Dependabot の設定ファイルは既定ブランチ（main）にあることが要件と考えられる（公式ページの該当箇所は調査で読んでおらず未確認）。本タスクでは develop に追加するため、有効になるのは v2.6.1 のリリースで main に届いた後と推測される。

| 案 | 内容 |
|---|---|
| A | リリースで main に届いてから有効になることを受け入れる（推奨） |
| B | `dependabot.yml` だけ先に main へ別途入れる（Git Flow の例外になり、main への直接の変更になるため非推奨） |

**推奨: A。** 理由: main への直接 push を禁じる規約に従う。D6 の既存ブランチの整理も、リリース後に行う。

**D8（項目 7）Spring Boot の minor 以上の更新を Dependabot で抑止するか**
ADR-002 は Spring Boot 4.2 への更新を別タスクとしている。

| 案 | 内容 |
|---|---|
| A | `org.springframework.boot:*` の minor・major を `ignore` で抑止し、patch のみ受ける（推奨） |
| B | 抑止しない（minor の PR が出るたびに、取り込むか閉じるかを判断する） |

**推奨: A。** 理由: 4.1 から 4.2 への移行内容は未確認で、別タスクの判断事項であるため、自動 PR で先行させない。

**D9（項目 6）業種一覧の使い回し方**

| 案 | 内容 |
|---|---|
| A | `findAllTargetCompanies` の先頭で業種一覧を 1 回だけ取得し、ループ内ではそのメモリ上の一覧（id→名称の Map、対象外業種 id の Set）を使う。呼び出し構造は変えない（最小変更） |
| B | `@Cacheable` のメソッドを別 Bean に分けてプロキシ経由で呼ぶ。ほかの呼び出し元（スケジューラなど）でもキャッシュが効く |

**推奨: A を主、B を必要な箇所にだけ併用。** 理由: A は 1 リクエストあたりの SELECT を社数に依存しない回数にでき、単体テストで検証しやすい。B は効果が広いが、プロキシ依存でテストが Spring コンテキスト付きになる。併用する箇所（`CompanySpecification.industryIdByCode4`・`targetCode4Set`、`ViewValuationInteractor.findGrahamIndustryZScore`、`SubjectSpecification`）は 3.2 項目 6 に列挙する。

### 重点観点
- 影響範囲分析（参照層 / 状態層 / データ層）の網羅: 3.3
- 三本柱（テスト戦略 / セキュリティ方針 / ドキュメント計画）の確認・更新: 3.4、3.5
- スコープ確定（コア / 後回し / 対象外）: 3.6 の完了条件
- 依存追加判断: 新規の依存ライブラリは追加しない（Dependabot の設定ファイルと GitHub Actions の版のみ）。ADR は起票しない（3.5）
- 完了条件（機能要件 / テスト要件 / ドキュメント要件 / スコープ外）: 3.6
- 推測・未計測の明示: 3.8

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-29 |
| 回答日 | 2026-11-29 |
| **結論** | **合格** |
| **コメント** | 「決定事項 D1〜D9 はすべて推奨案」。D1=B、D2=A、D3=B、D4=A、D5=B、D6=A（実行は承認者の指示で行い、本タスクでは手順の文書化まで）、D7=A、D8=A、D9=A を主に B を必要な箇所にだけ併用 |

---

## Gate 2: 最終確認

### レビュアー向けサマリ
- **判断してほしいこと**: 実装と検証の結果を見て、develop へのマージと v2.6.1 のリリース準備に進めてよいか。本番リリースそのものは、直前に別途承認を得る。
- **重要な変更ポイント**: 実装後に記入する。
- **確認してほしい観点**: 実装後に記入する。

### 重点観点
- 差分レビュー
- 動作確認結果（実機・実環境）
- 副次影響
- ドキュメント整合性

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-29 |
| 回答日 | 2026-11-29 |
| **結論** | **合格** |
| **コメント** | 合格。画面の応答時間は本番リリース後に計測して報告する。10 秒を超えた場合は次点の原因とあわせて相談する |

---

<details>
<summary>AI 作業ログ（ステップ 1〜5 の詳細・通常時は折りたたみ）</summary>

### ステップ 1: 把握・整理

#### 1.1 合意事項（変更しない）
- 範囲は 7 項目（上記の要約）。承認者がタスクの範囲を決定している。
- 1 ブランチ（`feature/post-modernize-followups`）・項目ごとのコミット。Gate は全体で 1 回ずつ。
- ソース・設定・テストの変更は Gate 1 合格後に行う（本記録の作成時点では文書 2 ファイルのみ）。
- リリースは Gate 2 合格後に v2.6.1 として本番へ出す。直前に承認を得る。
- 既存の Flyway ファイルは編集せず、変更が要るときは新しいバージョンを足す（CLAUDE.md の規約）。
- 既存プロジェクトの規約とデファクトスタンダードが食い違う場合は、既存の規約に従う（グローバル規約）。

#### 1.2 確認した事実と、確認できなかった点
**確認した事実（コードと設定を読んで確認）**
- 項目 1: `CONTRIBUTING.md` は 6 ステップ構成で、ステップ 4「テスト設計」に Gate 2、ステップ 6「多軸検証」に Gate 3 を割り当て、「Gate 1 / Gate 3 は人間レビュアの承認が必須」と書いている。正本の [workflow.md](../guideline/workflow.md) と [human-checkpoints.md](../guideline/human-checkpoints.md) は 5 ステップ・2 Gate（Gate 1 = 設計の承認、Gate 2 = 最終確認）。
- 項目 2: `.github/workflows/pipeline.yml` の `uses:` は 4 件。`ci` ジョブは checkout v7・setup-java v6・upload-artifact v7、`release` ジョブは checkout v4（`fetch-depth: 0`、後続の push のため認証を保持する既定に依存）。ADR-002 と親タスクの記録は、v7 が Node 24 と Actions Runner v2.327.1 以上を要件とし、runner の版が未確認だったために据え置いたと記している。self-hosted runner は 2.338.2 と確認されている（承認者の申告。リリース計画の記録にも同値がある）。
- 項目 3: 上記 D1 の前提のとおり。`app.config.view.corporate.size` を読む `@Value` は main の Java に無く、`application.yml` と `application-prod.yml` の同名キーは参照されない設定である。Playwright 系 3 テスト（`MobileScreenshotRegressionTest`、`Phase8ScreenSnapshotTest`、`ComputedStyleRegressionTest`）は `app.config.view.corporate.size=100000` を指定して index の絞り込みを外すつもりだが効かない。`/v3/index` の期間絞り込みは DB の `view_filter_setting.corporate_size`（既定 300）から来る。`edinet-list.size` と `ranking-exclude-days` は `@Value` で読まれるため、テストの上書きは有効。
- 項目 4: `EdinetClient.copyFile` は zip の先頭バイトを検査した後 `Files.copy(file, path)` を一時ファイル・オプション・完了検証・失敗時の削除なしで呼ぶ。`EdinetClient.acquisition` は `FileAlreadyExistsException` を原因に持つ `ResourceAccessException` を「既存ファイルあり」の分岐として成功扱いにし、既存 zip の完全性を見ない。企業コード一覧の取得（`EdinetCodeListClient`）は `REPLACE_EXISTING` で上書きする。
- 項目 5: `FileOperator.decodeZipFile` は `new File(fileOutputPath, zipEntry.getName())` をエントリ名の検証なしに書き出し先に使う（確認した）。
- 項目 6: `IndustrySpecification.inquiryIndustryList()`（`@Cacheable`）を同一クラス内から `inquiryIndustryList()` と呼ぶため、プロキシを通らずキャッシュが効かない。`CompanySpecification.industryIdByCode4()` と `targetCode4Set()` も同一クラス内から `inquiryAllTargetCompanies()`（`@Cacheable`）を呼ぶ。`findAllTargetCompanies` は全社を走査して、各社で業種名の変換と対象外業種の判定を行う。
- 項目 7: `.github/` 配下は `workflows/pipeline.yml` のみで、`dependabot.yml` は無い。`pipeline.yml` は `on: workflow_dispatch` のみ。リモートに `origin/dependabot/maven/org.jsoup-jsoup-1.23.2` と `origin/dependabot/npm_and_yarn/src/main/frontend/*` の 6 本がある。公式ドキュメントでは、target-branch を指定したエコシステムのセキュリティ更新は既定ブランチ向けになり、必須キーは `version: 2`・`updates`・`package-ecosystem`・`directory(ies)`・`schedule.interval`、`open-pull-requests-limit` の既定は 5（セキュリティ更新は別枠で 10）。

**確認できなかった点（隠さず列挙。一覧は 3.8）**
- 本番の件数・秒数・クエリ数、本番の応答時間の内訳（Zipkin・Actuator は未参照）。
- 固定された書類の件数（DB 未参照）、管理 API・スケジューラ側に状態を戻す処理が無いか。
- `actions/checkout@v7` の入力仕様の変更（`fetch-depth`・認証保持）。公式 README の確認が要る。
- Dependabot: 設定ファイルが既定ブランチにある必要があるか、既存ブランチの向き先、GitHub の設定画面でのセキュリティ更新の有効状態。
- `ViewCorporateInteractor` の前後ナビが filter 後の一覧を使うか、`edinet-list-detail` の期間絞り込み、`BacktestInteractor` の日付依存（seed の影響の周辺）。

### ステップ 2: プロトタイピング
該当なし（画面の見た目を変える設計ではない。画面応答時間の修正は返す値を変えない）。

### ステップ 3: 設計（影響設計＋テスト設計）

#### 3.1 項目の順序と根拠
| 順 | 項目 | 理由 |
|---|---|---|
| ① | 項目 1: CONTRIBUTING の体系の是正 | 文書のみ。独立 |
| ② | 項目 2: release ジョブの checkout 版 | 1 行差分。独立 |
| ③ | 項目 3: seed の固定日付（3a テスト、3b D1 の決定内容、死んだ yml 設定の削除） | テストの安定化を先に済ませ、後続項目のテスト実行を日付に依存させない |
| ④ | 項目 5: Zip Slip | 小さく独立。⑤ と同じ `FileOperator` を触るため、先に入れて ⑤ の差分を見やすくする |
| ⑤ | 項目 4: 書類ダウンロードの途中失敗 | `EdinetClient`・`FileOperator`・`DocumentInteractor`（D2 の決定内容）に及ぶ |
| ⑥ | 項目 6: 画面応答時間 | 最も影響が大きく、検証が本番に依存するため、変更を独立したコミットにする |
| ⑦ | 項目 7: Dependabot | 設定ファイルと文書。リリースで main に届くまで有効にならない（D7） |

各項目を独立してビルド・テストが通る状態でコミットする。

**全項目に共通する合格条件**
- C1: `./mvnw test -DexcludedGroups=playwright` が全件成功し、件数が着手時の測定値（着手時に記録する）を下回らない。
- C2: `./mvnw clean package -DskipTests` が成功する（frontend ビルドを含む）。
- C3: `./mvnw checkstyle:check` が通り、PMD・SpotBugs の新規指摘がない（あれば修正するか理由を証跡に残す）。
- C4: Playwright タグのテスト（基準画像 20 枚）がローカルで通る（項目 3 の前後と、項目 6 の後で実行）。

#### 3.2 項目ごとの変更対象・方針・止まって相談する条件

**項目 1: CONTRIBUTING.md の体系の是正**
- 変更対象: `CONTRIBUTING.md` の「開発フロー」節（6 ステップの列挙と、末尾の「Gate 1 / Gate 3」の一文）。
- 方針: [workflow.md](../guideline/workflow.md) の 5 ステップ（1 把握・整理、2 プロトタイピング、3 設計〔影響設計＋テスト設計〕= Gate 1、4 実行サイクル〔テストファースト実装〕、5 実装作業後の検証 = Gate 2）に合わせて書き直す。末尾は「Gate 1 / Gate 2 は人間レビュアの承認が必須です（スキップ不可）」とする。ステップの列挙を残す理由は、読み手が CONTRIBUTING だけで全体像を掴めるようにするため（正本は workflow.md で、詳細へのリンクを残す）。
- 検討した別案: 「Gate 3」を「Gate 2」に直すだけ（6 ステップとテスト設計への Gate 2 の割り当てが残り、矛盾が続く）、ステップの列挙をやめてリンクのみにする（二重管理は消えるが読みやすさが落ちる）。いずれも採らない。
- あわせて、Dependabot の運用（D4・D5 の決定内容）と、`docs/notes` 側の旧体系の語（未精査）を grep で確認する。正本ではない履歴は直さない。
- 止まる条件: ステップの定義について、workflow.md と human-checkpoints.md の記述が食い違っている場合。

**項目 2: release ジョブの checkout 版**
- 変更対象: `.github/workflows/pipeline.yml` の `release` ジョブの `uses: actions/checkout@v4` を `@v7` へ（1 行）。`ci` ジョブと同じ版にそろえる。
- 方針: 据え置きの理由（runner の版が未確認）は、runner 2.338.2 の確認で解消している。`with`（`fetch-depth: 0`）と認証保持の既定が v7 でも同じ意味であることを、着手時に公式 README と release notes で確認する（未確認）。意図の固定のために `persist-credentials: true` を明示するかは、着手時の確認結果で決める（後続の push が認証保持に依存しているため、明示しても害はない）。
- 検証できないこと: `release` ジョブは本番を入れ替えるため、ローカルで実行できない。「CI のみ」の実行（`version` 空欄）は `ci` ジョブしか動かさず、`release` ジョブの checkout は通らない。したがって、この変更が効くかはリリース時にしか確かめられない。緩和策として、リリース前に actionlint（ラベル `fundanalyzer` が未知という指摘のみ許容）で構文を確認し、リリース失敗時は親タスクの手順（main・タグ・develop の戻し方）に従う。
- 止まる条件: v7 の入力仕様が変わり、`fetch-depth` または認証保持が同じ意味でない場合。

**項目 3: seed の固定日付**
- 3a（テスト側）
  - 変更対象: Playwright 系 3 テスト（`MobileScreenshotRegressionTest`、`Phase8ScreenSnapshotTest`、`ComputedStyleRegressionTest`）と、`application.yml`・`application-prod.yml` の `app.config.view.corporate.size`（読む箇所が無い設定）。
  - 方針: 3 テストの準備段階（`@BeforeAll` / `@BeforeEach`）で `view_filter_setting.corporate_size` を大きい値に更新する（`ViewFilterSettingSpecification.updateSetting` などの既存の更新経路、または `@Sql`。着手時に既存の呼び出し方を確認して手本を決める）。効いていない `app.config.view.corporate.size=100000` の指定行は削除する。`application.yml` と `application-prod.yml` の死んだ設定も削除する（本番の挙動は変わらない。yml に残す意図が無いかは着手時に履歴で確認する）。実効設定が DB であることは、`application.yml` のコメントではなく CLAUDE.md の「永続化」付近に 1 行書く（3.5）。
  - 効いていることの確認: `corporate_size` を小さい値（例 1）にしたときに index が空になる負のテストを一度手元で実行し、更新が効くことを確かめる（現状の無効な上書きを同じ手順で検出できる）。
  - 基準画像: 画面の見た目は変えないため、撮り直さない。
- 3b（dev の seed）: D1 の決定に従う。推奨の案 B の場合、`application-dev.yml` の `edinet-list.size`・`ranking-exclude-days` を拡大し、`view_filter_setting.corporate_size` を更新する新しい dataset マイグレーション（`V1.0.5` 以降）を足す。既存の Flyway ファイルは編集しない。本番の `spring.flyway.locations` は `db/migration` のみで dataset を含まないため、いずれの案も本番に適用されない。Playwright テストも dev プロファイルで動くため、dev の設定値を広げた結果、基準画像が変わらないことを C4 で確認する。
- 日付の依存の調査結果（確認した事実。外れる日は `now - N 日` の窓から外れる最初の日）

| 画面 | 窓の根拠 | seed の日付 | 外れる日 |
|---|---|---|---|
| `/v3/index` | `ViewCorporateInteractor` の `submitDate.isAfter(now - corporateSize)`、DB の `corporate_size` = 300 | 9003/140 = 2026-02-13、9002/140 = 2026-02-14（V1.0.1） | 2026-12-10 / 2026-12-11 |
| 同上 | 同上 | 9001・9004・9005 = 2026-03-25 | 2027-01-19 |
| 同上 | 同上 | 9009・9010 = 2026-03-26（V1.0.2） | 2027-01-20 |
| 同上 | 同上 | 9003/120 = 2026-03-27 | 2027-01-21 |
| 同上 | 同上 | 9006・9007・9008 = 2026-04-10（V1.0.2） | 2027-02-04（メイン表示の seed がすべて消える） |
| `/v3/index` | 同上 | 9111 = 2025-06-25（V1.0.3 分割シナリオ） | 一覧からは外れている。`/v3/corporate?code=9111` の直接指定は未確認 |
| `/v3/edinet-list` | `edinet-list.size` = 400 | 2026-02-13、02-14、03-25、03-27 | 2027-03-20、03-21、04-29、05-01 |
| `/v3/analysis`（ランキング） | `ranking-exclude-days` = 90 | valuation_view 5 行の `target_date` = 2026-04-30 | 2026-07-30 以降（dev では空になっている） |
| `/v3/analysis`（古さバッジ） | `ranking-stale-badge-days` = 45 | 同上 | 2026-06-15 以降は常に「古い」（空にはならない） |
| `/v3/corporate` チャート | `CorporatePresenter` の `now.minusDays(30/90/180/365)` 直書き | 株価・minkabu = 2026-04-30 以前 | 30 日表示は 2026-05-30 以降、180 日表示は 2026-10-27 以降が空。365 日表示は 2027-04-30 以降。「全期間」は日付に依存しない |
| 株価未更新アラート | `company-staleness-alert-days` = 14 | 株価 2026-04-30 | 2026-05-14 以降は常に表示 |

  V1.0.4（backtest）は 2024-07〜2025-07 の固定日付で、判定日が固定の検証用。`now` 基準の絞り込みは grep では見つからなかった（`BacktestInteractor` 側は未精査）。
- Playwright 基準画像（20 枚）の日付依存（推測。日付を進めた実行はしていない）: `/v3/index` の基準は 2027-01-19 以降に一覧の行が変わり、`corporate.size` の上書きが効かないため失敗する見込み。`/v3/corporate?code=9001` の前後ナビは他社の表示有無に依存する可能性がある（未確認）。`/v3/analysis`・`/v3/edinet-list` は日付で変わらない見込み。`freezeVolatileContent` が固定するのはフッターの版・会社リスト更新日・株価未更新の (N 日) のみ。
- 止まる条件: 3a の更新が `@SpringBootTest` の他のテストに副作用を及ぼす（DB の共有状態）場合。基準画像が 0.1% を超えて変わる場合。

**項目 5: zip 展開の Zip Slip 対策**
- 変更対象: `FileOperator.decodeZipFile`（`src/main/java/.../client/file/FileOperator.java`）、`FileOperatorTest`。
- 方針: 各エントリの書き出し先を正規化（`toPath().normalize()` と展開先の絶対パス）し、展開先ディレクトリの配下に収まらないエントリ（`../` を含む名前、絶対パス、ドライブ文字つきの名前）は拒否して例外を投げる。拒否時は、その zip の展開を中止する（部分展開を最終名のディレクトリに残さない。項目 4 の一時ディレクトリ方式と組み合わせる）。例外は `IOException` 系にして、`ScrapingInteractor.download` の既存の解凍失敗の経路（`decoded=ERROR`、ログ）に乗せる。エントリ名はログに出す際に、制御文字を除くか長さを制限する。
- 検討した別案: 展開先ディレクトリ名の検査だけで済ませる（`File.getCanonicalPath` のみ）案は、Windows のドライブ文字・UNC・代替データストリームの扱いが環境依存になるため、`Path` の正規化と配下判定を採る。標準の Java API で足り、新しい依存は加えない。
- セキュリティ上の位置づけ: 入力元は EDINET API（HTTPS）のみで、第三者が zip を差し込む経路は確認されていない。緊急ではないが、防御的に直す。
- 止まる条件: 正常な EDINET の zip（日本語名・サブディレクトリを含む）を誤って拒否する場合（`MS932` の文字コード、サブディレクトリの扱いを既存の正常系テストで守る）。

**項目 4: 書類ダウンロードの途中失敗**
- 前提: 以降の挙動はコードを読んだ机上追跡で、実行・再現はしていない。`Files.copy` の途中失敗時に対象ファイルが不完全なまま残りうることは JDK の Javadoc に基づく既知事項で、本調査では実行確認していない。
- 処理の流れ: `ScrapingInteractor.download` は ①`EdinetClient.acquisition`（zip を `pathEdinet/年/月名/提出日/docId.zip` に保存）→ ②`downloaded=DONE` → ③`FileOperator.decodeZipFile`（`pathDecode/…/docId/` に展開）→ ④`decoded=DONE` の順で、解凍の `IOException` は `decoded=ERROR`。`DocumentInteractor.downloadIfNeeded` は `downloaded` が `NOT_YET` / `HALF_WAY` のときだけ動き、まず decode 側に `docId` と同名のディレクトリがあるかだけを見て、あれば `downloaded`・`decoded` を両方 `DONE` にし、無ければダウンロードする。ディレクトリの中身は見ない。
- 失敗パターン（机上追跡）
  - P1（接続が切れる・アプリ生存）: `copyFile` の `IOException` が再試行され、2 回目の `Files.copy` が `FileAlreadyExistsException`（途中まで書かれた zip が残っている）になり、成功扱いで `downloaded=DONE`、欠けた zip を解凍して `decoded=ERROR` で固定される。欠けた zip は残り、再ダウンロードしても同じ分岐に入る。
  - P2（ダウンロード中にプロセスが止まる）: DB は `NOT_YET`、欠けた zip が残り、再実行時は P1 と同じ経路になる。
  - P3（ダウンロード後〜解凍の途中で停止）: `downloaded=DONE`・`decoded=NOT_YET` で、部分展開ディレクトリが残り、再試行経路が無く固定される。
  - P4（解凍中の `IOException`）: `decoded=ERROR` で固定され、部分展開ディレクトリが残る。
  - 部分展開ディレクトリが「取得済み」と誤判定されるのは、`downloaded` が `NOT_YET` / `HALF_WAY` で同名のディレクトリがあるときに限られる。通常の流れでは P3・P4 は `downloaded=DONE` になっているため起きにくい（手で `NOT_YET` に戻した場合など）。zip の残骸が「取得済み」と誤判定されることは、`FileAlreadyExistsException` を成功扱いにする分岐が完全性を見ずに既存 zip を再利用するため、成立する（コードで確認した）。
- 原因: 書き込みが最終パスへ直接で、完了の判定が「ファイル・ディレクトリの存在」だけ。さらに既存を成功扱いにするため、不完全な zip が残り続ける。解凍後の状態に再試行経路が無い。
- 方針（推奨案。検討した 3 案は下記）
  1. zip は `docId.zip.part` に書き、全量のコピーが成功してから `Files.move(..., ATOMIC_MOVE)` で最終名にする。失敗時は `.part` を削除する。この変更で、`FileAlreadyExistsException` の「既存なら成功扱い」の分岐は「最終名の zip が存在すれば完全」という意味になり、そのまま成り立つ。`.part` が残っていた場合は上書きして再取得する。
  2. 解凍は `docId.tmp` に展開し、全エントリの展開が成功してから `docId` へ移す。失敗時は一時ディレクトリを削除する（項目 5 の拒否もここで失敗扱いにする）。最終名の `docId` ディレクトリは「完全に展開された」ことの印になる。
  3. 起動時に `*.part` と `*.tmp` を掃除する処理を併用し、プロセス停止（P2・P3）で残った一時物を消す。
  4. 再試行経路: D2 の決定に従う（推奨 A: `downloaded=DONE` かつ `decoded=NOT_YET` の書類を自動で再解凍し、zip が無ければ `downloaded` を `NOT_YET` に戻して再取得する）。
- 検討した別案: 失敗時の後始末（catch で削除）だけを入れる案（P2・P3 のプロセス停止を防げない。方針 1〜3 の補助とする）、`REPLACE_EXISTING` に変えて `FileAlreadyExistsException` の分岐を廃止する案（残骸の再利用は無くなるが、既存の冪等性＝取得済みならダウンロードしないことを失い、解凍側の P3・P4 も直らない。企業コード一覧は元から上書き方式）。いずれも単独では採らない。
- ファイルの最終パスは変えないため、既存の保存ファイルとの互換は保たれる。
- 検証できないこと: 実際の接続断を再現した確認は、ローカルの MockWebServer で本文の途中切断を再現する方法が現実的だが、本番の EDINET との挙動は確かめられない。
- 止まる条件: `Files.move(..., ATOMIC_MOVE)` が本番の Windows のボリュームで使えない（別ボリュームや非対応の場合）。その場合は同一ディレクトリ内の `.part` を使う前提で再確認し、使えなければ相談する。解凍後に最終名へ移す際、既存の `docId` ディレクトリが（P3・P4 の部分展開として）残っている場合の扱い（削除して置き換えるか）を着手時に確定する。

**項目 6: 画面の応答時間**
- 前提: 件数・秒数はすべて机上の見積もりで、本番の DB・ログ・Zipkin のトレースは参照していない（未計測）。報告値は `GET /v3/corporate` と `GET /v3/analysis` が各 約 20〜25 秒。
- 呼び出し経路（確認した）: `GET /v3/corporate` は `CorporatePresenter` → `ViewService.getCorporateDetailView`（業種・評価・株価の取得）と `getGrahamIndustryZScore`（`ViewValuationInteractor.findGrahamIndustryZScore`）、`getValuationView`。`GET /v3/analysis` は `AnalysisPresenter` → `getAllValuationView`（`viewAllValuation`、`@Cacheable("allValuationView")`）と `getStaleStockCompanies`（`findStaleCompanies`、`@Cacheable("staleStockCompanies")`）。htmx の遅延ロード（バックテスト、分布、個別チャート）は click 時のみで、初期表示には含まれない。両 GET の経路に外部サイトへの取得（`JsoupClient` / `importStockPrice`）は無い（確認した）。本番のサーキットブレーカー統計に nikkei・minkabu 各 10 件があることの由来は、スケジューラまたは画面の「株価取得」ボタン（POST）と推測され、画面の GET が原因とは言えない（ログ未確認）。
- キャッシュの状況（確認した）: 本番は Caffeine の `expireAfterWrite=5m,recordStats`、dev は `expireAfterWrite=0s`（事実上キャッシュ無し）。`@CacheEvict` は無く TTL のみで失効する。dev では本番のキャッシュ挙動を再現できない。
- 原因候補（効きそうな順。いずれも秒数は未計測）
  1. **最有力: `@Cacheable` の自己呼び出しで効かず、全社ループの中で業種テーブルを毎回 SELECT している。** `CompanySpecification.findAllTargetCompanies` は company（code が非 null の全社）を走査し、各社で `industrySpecification.convertFromIdToName`（`.map` のため全社分）と、`lived` の後に `industrySpecification.isTarget`（対象外業種 7 件それぞれで `convertFromNameToId`）を呼ぶ。これらは同一クラス内の `inquiryIndustryList()` を `this` 経由で呼ぶため、プロキシを通らず `industryDao.selectAll()` が毎回 SELECT される。1 社あたり最大 1 + 7 = 8 回（industry は約 40 行）。さらに `industryIdByCode4()`・`targetCode4Set()` は `inquiryAllTargetCompanies()` を `this` 経由で呼ぶため、そのキャッシュも素通りして毎回 `findAllTargetCompanies` を実行する。`GET /v3/corporate` は 1 リクエストで全社ループが 2 回（`findGrahamIndustryZScore` 内の `viewAllValuation` と `industryIdByCode4`）、`GET /v3/analysis` はキャッシュが空のとき 2 回（`viewAllValuation` と `findStaleCompanies`）走る。推測（未計測）: 上場企業数 N を約 3,900 とすると、1 回あたり約 31,000 クエリ、2 回で約 62,000 クエリ。1 クエリ 0.2〜0.4 ms なら 12〜25 秒となり、報告値と桁が合う。N と 1 クエリあたりの実測値は未確認。
  2. 1 銘柄の z スコアのために、valuation_view 全件を読んで全業種の平均・標準偏差を計算し直している（`findGrahamIndustryZScore`。結果のキャッシュ無し）。単体では数十〜数百 ms の見込み（推測）。
  3. 財務諸表値の取得で、科目テーブルを毎回全件 SELECT し、科目ごとに 1 クエリ（`SubjectSpecification.findBsSubjectList` も `this` 経由でキャッシュ無効）。数百クエリ・0.1〜1 秒程度（推測）。
  4. 同一リクエスト内の重複取得（株価履歴を複数回、`findLatestDocument` を 2 回、`viewAll()` を前後ナビのためだけに全件取得）。合計でも 1 秒未満の見込み（推測）。
  5. `/v3/analysis` 固有: `stock_price` の全件 `GROUP BY`（`selectLatestTargetDateAll`）。行数次第で数百 ms〜数秒（推測。5 分キャッシュで 2 回目以降は無い）。
  6. キャッシュ TTL（5 分）超過のたびに再び重くなる。株価スケジューラ（毎時 0 分起動、実行時刻は 5・6・7・13・15・17 時）が全社の株価履歴を 1 社ずつ全件読むため、その時間帯は更に遅い可能性（推測）。Hikari の最大 50 は枯渇しにくい見込み。
- 修正方針（推奨）
  1. `findAllTargetCompanies` の先頭で業種一覧を 1 回だけ取得し、id→名称の Map と対象外業種 id の Set を作ってループ内で使う（D9 の A。最小変更）。業種を引く `IndustrySpecification` の `convertFromIdToName`・`convertFromNameToId`・`isTarget`・`resolveCoefficient` が、キャッシュ付きの一覧を通る（または 1 回取得した一覧を引数で受ける）形にして、自己呼び出しを解消する。
  2. `CompanySpecification.industryIdByCode4`・`targetCode4Set` が、キャッシュ付きの `inquiryAllTargetCompanies` を通る構成にする（別 Bean 経由、または結果自体を `@Cacheable` にする。D9 の B を必要な箇所にだけ使う）。
  3. `ViewValuationInteractor.findGrahamIndustryZScore` が、キャッシュ付きの `viewAllValuation` を使う、または z スコアの Map 全体をキャッシュする（全銘柄で共通の値のため）。
  4. `SubjectSpecification` の `findBsSubjectList`・`findPlSubjectList` も同様に、キャッシュ付きの一覧を使う。
  - 返す値は変えない。次点の原因（2〜6）は、修正 1〜4 の後に計測して残存を確かめ、残れば別項目として報告する（本タスクの範囲は 1〜4。次点の扱いは 3.6 のスコープ外に記載）。
- 検討した別案: キャッシュ TTL の延長・起動時ウォームアップ（修正後にも初回表示と 5 分ごとの再計算が残るため補助。夜間バッチ主体であるため 5 分の根拠は未確認で、延長の可否は承認者の判断が要る。本タスクでは扱わない）、company と industry を JOIN して対象外業種を WHERE で除外する SQL 1 本化（最速だが `lived` やモデル係数などの業務ルールが Specification に分散し、変更範囲が大きいため採らない）。
- 修正の前後を比べる方法
  - テスト（ローカル）: `@MockitoSpyBean` などで `IndustryDao.selectAll` の呼び出し回数を数え、対象企業数 N（例 1,000）に関わらず 1 回以下であることを検証する。dev の H2 は seed が少数社で時間では再現しないため、回数で再現する。修正前に同じテストを書いて失敗することを確認してから修正する（TDD）。
  - 本番（読み取りのみで確認）: Actuator（本番は 8990）の `http.server.requests`（uri 別）で `/v3/corporate`・`/v3/analysis` の所要時間を、修正前のリリースと修正後で比較する。`cache.gets`（hit / miss、`recordStats` 有効）で `allTargetCompanies`・`allValuationView`・`industryList` のヒット率を見る。`hikaricp.connections.acquire` の回数をクエリ数の目安にする。`/v3/analysis` を 5 分以内に 2 回続けて呼び、2 回目が速ければ「キャッシュが空のとき全社ループが走る」説を支持する。Zipkin の ViewService のトレース（`@Observed`）で `getGrahamIndustryZScore` と `getCorporateDetailView` の所要時間を見る。MySQL の `SHOW GLOBAL STATUS LIKE 'Questions'` を表示の前後で比較する方法もあるが、本番への接続は承認者の許可を得て行う。
  - 注意: 本番へはリリースしてからしか確かめられない。リリース前に本番で修正前の値を読み取り、記録しておく。
- 合否基準: D3 の決定に従う。
- 止まる条件: 修正後の SELECT 回数は減るが、本番の応答時間が基準に届かない場合（次点の原因の扱いを相談する）。キャッシュの使い回しで、更新後の値が画面に反映されない（古い値を返す）問題が見つかった場合。

**項目 7: Dependabot**
- 変更対象: `.github/dependabot.yml`（新規）、`CONTRIBUTING.md`（運用の追記）。
- 設定案（D4〜D8 の決定で確定する。キー名は公式のオプション一覧で確認した）

```yaml
version: 2
updates:
  - package-ecosystem: "maven"
    directory: "/"
    target-branch: "develop"
    schedule:
      interval: "weekly"
      day: "monday"
      time: "09:00"
      timezone: "Asia/Tokyo"
    open-pull-requests-limit: 5
    cooldown:
      default-days: 3
    groups:
      maven-minor-patch:
        update-types: ["minor", "patch"]
    ignore:
      - dependency-name: "org.springframework.boot:*"
        update-types: ["version-update:semver-minor", "version-update:semver-major"]
    commit-message:
      prefix: "build(deps)"
    labels: ["dependencies"]

  - package-ecosystem: "npm"
    directory: "/src/main/frontend"
    target-branch: "develop"
    schedule:
      interval: "weekly"
      day: "monday"
      time: "09:00"
      timezone: "Asia/Tokyo"
    open-pull-requests-limit: 5
    cooldown:
      default-days: 3
    groups:
      npm-minor-patch:
        update-types: ["minor", "patch"]
    commit-message:
      prefix: "build(deps)"
    labels: ["dependencies"]

  - package-ecosystem: "github-actions"
    directory: "/"
    target-branch: "develop"
    schedule:
      interval: "monthly"
      timezone: "Asia/Tokyo"
    commit-message:
      prefix: "ci(deps)"
    labels: ["dependencies"]
```

- 補足
  - `ignore` は D8 で A を選んだ場合のみ入れる。npm の major はグループに入れず個別の PR にする（上記は minor・patch のみをグループ化）。
  - Playwright は CI から除外されているため、npm 更新の PR は見た目の崩れを CI で検知できない。CONTRIBUTING に、フロントエンドの更新 PR はマージ前にローカルで Playwright を実行する手順を書く。
  - 公式文書では、`cooldown.default-days` の既定は 3 日で、セキュリティ更新には適用されない。`labels` の値の事前作成の要否は未確認（ラベルが無い場合に PR 作成が失敗しないかを、有効化後に確かめる）。
- 検証: YAML の文法は、SchemaStore の dependabot-2.0 スキーマで検証する方法がある（着手時に採用可否を決める。actionlint の対象ではない）。GitHub 上の有効化後の確認（Insights の Dependabot の画面で構文エラーが無いこと、PR の向き先・コミット prefix・グルーピング、セキュリティ更新が main 向けのままであること）はリリース後にしかできない（D7）。
- 止まる条件: 公式文書と異なるキーの扱い（`cooldown` や `groups` の仕様）が、有効化後のエラーで判明した場合。

#### 3.3 影響範囲分析とインフラ影響チェック

**参照層（該当）**: 変更属性はシンボル参照の変更（メソッドの呼び出し構造・シグネチャ、テストの設定）。
| 対象 | 範囲 | 検出方法 |
|---|---|---|
| `IndustrySpecification` の業種を引くメソッド（`convertFromIdToName`・`convertFromNameToId`・`isTarget`・`resolveCoefficient`） | 呼び出し元を grep で洗い出す（`CompanySpecification`、`ViewValuationInteractor`、分析・評価・バックテスト系の Interactor）。シグネチャを変える場合は全呼び出し元とテスト | コンパイル、既存の Specification・Interactor のテスト |
| `CompanySpecification.industryIdByCode4`・`targetCode4Set`・`inquiryAllTargetCompanies` | 株価スケジューラ（`StockScheduler`）、`ValuationInteractor`、`BacktestInteractor`、`DistributionInteractor` など、対象企業を使う箇所 | grep、各 Interactor のテスト |
| `ViewValuationInteractor.findGrahamIndustryZScore`、`SubjectSpecification.findBsSubjectList` / `findPlSubjectList` | `ViewService`、`FinancialStatementSpecification` | コンパイル、既存テスト |
| `EdinetClient.copyFile` / `acquisition`、`FileOperator.decodeZipFile` | `ScrapingInteractor.download`、`DocumentInteractor.downloadIfNeeded`、`EdinetClientTest`、`FileOperatorTest`、`ScrapingInteractorTest` | コンパイル、既存テスト |
| Playwright 系 3 テストの設定上書き、`app.config.view.corporate.size` | 3 テストと `application.yml`・`application-prod.yml`。他の参照が無いことを grep で再確認 | grep、C4 |
| 文書の「6 ステップ」「Gate 3」 | `CONTRIBUTING.md`。他の `*.md`（`docs/notes` を含む）を grep | grep |
| `pipeline.yml` の `release` ジョブの checkout | 1 行 | actionlint |
| 追加ファイル | `.github/dependabot.yml`（新規）、新しい dataset マイグレーション（D1 で案 B・A を選んだ場合のみ、dev 専用） | スキーマ検証、dev 起動 |

**状態層（該当）**: 書類の `downloaded`（`NOT_YET` / `DONE` / `ERROR` / `HALF_WAY`）と `decoded`（`NOT_YET` / `DONE` / `ERROR`）の遷移。既存の遷移は変えず、D2 の決定に応じて再試行の遷移を足す。

| 遷移前の状態（downloaded / decoded） | 事象 | 遷移先（推奨 D2-A の場合） | 備考 |
|---|---|---|---|
| NOT_YET / NOT_YET | ダウンロード成功・解凍成功 | DONE / DONE | 変更なし |
| NOT_YET / NOT_YET | ダウンロード中に接続断・プロセス停止 | 変わらず（最終名の zip は残らない） | 変更点（旧: 欠けた zip が残る） |
| DONE / NOT_YET | 解凍中にプロセス停止（取り残し） | 再実行の処理で再解凍し DONE / DONE。zip が無ければ NOT_YET / NOT_YET に戻して再取得 | 追加（旧: 固定） |
| DONE / ERROR | 解凍失敗（壊れた zip、Zip Slip の拒否など） | 変わらず（D2-A では自動対象外） | 恒久的な原因に絞られる |
| HALF_WAY / NOT_YET | `isRetry` の失敗 | 既存どおり再試行 | 変更なし |
| 任意 | 同名ディレクトリのみが残る | 最終名のディレクトリは完全展開の印（一時ディレクトリ方式）。部分展開の最終名ディレクトリは作られない | 変更点 |

矛盾遷移の排除: `decoded=DONE` は完全展開のときだけ付く。`downloaded=DONE` かつ最終名の zip が無い状態は、再取得（`NOT_YET` へ戻す）で解消する。無限の再試行を避けるため、`ERROR` は自動対象外とする。

**データ層（該当なし）**: スキーマ変更・本番データの変更・マイグレーションの追加は無い（本番）。D1 の案 B（または A）を選んだ場合は、dev 専用の dataset マイグレーションが加わるが、本番の Flyway は dataset を読まないため本番に適用されない。過去に固定された書類（`decoded=NOT_YET` / `ERROR`）の件数は DB 未参照で未確認。件数が多い場合に、再処理を本番 DB の更新（状態の UPDATE）で行うかは、リリース承認時に別途判断する（本タスクの範囲外）。

**インフラ影響チェック（infra-impact-checklist.md、A〜J）**
| カテゴリ | 判定 | 内容 |
|---|---|---|
| A 処理時間・タイムアウト | 該当 | 項目 6 は画面の応答時間そのものが対象（基準は D3）。項目 4 の一時ファイル方式は書き込みと移動の分だけ増えるが、ファイルの大きさに対して小さい見込み（未計測）。HTTP のタイムアウト値は変えない |
| B 外部サービス連携 | 該当 | EDINET・株価サイトへの呼び出しの回数と間隔は変えない。項目 4 は取得の再試行で同じ書類を再取得する回数が変わりうる（`.part` が残っていた場合の再取得など）が、既存の RateLimiter の範囲内。GitHub（Dependabot、Actions）の設定が加わる |
| C データストア・スキーマ移行 | 該当なし | スキーマ変更・マイグレーションの追加が本番に無い |
| D バッチ・非同期処理 | 該当 | スケジューラ・非同期処理が `CompanySpecification` などを使う（項目 6 で高速化）。項目 4 の再解凍経路は、既存のスクレイピング処理の中で動かし、新しいスケジューラは足さない。再解凍の対象が多い場合に処理時間が延びる点を、完了条件で確認する |
| E リソース | 該当 | 項目 6 のキャッシュの保持は業種一覧（約 40 行）と企業の一覧で、メモリは小さい見込み。項目 4 の一時ファイルは同一ボリュームの一時領域を使い、完了または失敗で消す。起動時の掃除で残りを消す |
| F 可用性・障害許容 | 該当なし | 構成・冗長性に変更なし（単一サービスのまま。リリース時の停止は既存手順） |
| G セキュリティ・認証認可 | 該当 | 項目 5 は展開先の外への書き出しを拒否する。エラーメッセージとログに、エントリ名をそのまま出さない配慮をする。認証認可の変更は無い。Dependabot はセキュリティ更新を受ける経路になる（D4） |
| H 監視・ロギング・アラート | 該当 | 項目 6 の効果測定に `http.server.requests`・`cache.gets`・`hikaricp.connections.acquire` を読み取りで使う（設定変更は無い）。項目 4・5 の失敗は既存のログ・`SystemEvent` の経路に乗せ、メッセージの形式を保つ |
| I デプロイ・リリース | 該当 | v2.6.1 のリリース。`release` ジョブの checkout 版が変わる（項目 2）。ロールバックは親タスクの手順（JAR、main・タグ・develop の戻し方）に従う。本タスクは DB のスキーマを変えないため、旧 JAR に戻しても DB の互換は保たれる |
| J 互換性・依存関係 | 該当 | 新規の外部ライブラリは追加しない（標準の Java API のみ）。GitHub Actions の版が上がる（checkout v4 → v7）。Dependabot により、依存更新の PR が流入する（D4〜D8） |

#### 3.4 三本柱の差分

**テスト戦略**（既存方針に追加する点）
- 採用: 修正前に失敗するテストを書く（TDD）。項目 6 は「SELECT 回数」を構造の基準として単体・Spring コンテキスト付きテストで検証する。項目 4・5 は壊れた zip・不正なエントリ名の入力を使った単体テストと、MockWebServer による本文途中切断の再現を採用する。
- 採用しない: 本番データ量での負荷試験（本番の秒数はリリース後の読み取りで確認する）。日付を進めた状態での実行（システム日付の差し替えは行わない。D1・項目 3a は設定値で日付依存を外す）。

**セキュリティ方針**
- 入力検証: zip のエントリ名を検証して展開先の外への書き出しを拒否する（項目 5）。
- 機密情報: 変更なし。API キーは URL クエリで渡るため、新しい例外メッセージ・ログにキーを含む URL を出さない（既存の仕様を保つ）。
- 依存ライブラリ: 新規の外部ライブラリは追加しない。Dependabot は設定追加のみで、PR の流入とその取り込みは別の判断（D4〜D8）。
- 認証認可: 変更なし（アプリ層は従来どおり認証なしでネットワーク境界に委ねる）。

**ドキュメント計画**: 3.5 のとおり。

#### 3.5 設計ドキュメント更新
- 更新: `CONTRIBUTING.md`（項目 1 の 5 ステップ・Gate 1 / 2、項目 7 の Dependabot の運用: main 向けのセキュリティ更新 PR の取り込み手順、PR の確認手順、フロントエンド更新のローカルでの Playwright 実行）、`CLAUDE.md`（「永続化」付近に、`/v3/index` の期間は DB の `view_filter_setting` が実効設定で、`app.config.view.corporate.size` は存在しないことを 1 行。`@Cacheable` は同一クラス内の呼び出しでは効かない点を「コーディング上の留意点」に 1 行）。
- 新規: なし（ADR は起票しない。理由: 技術選定ではなく不具合修正と運用整備で、Dependabot は標準の仕組みの採用であり、案と理由は本記録の D4〜D8 に残す）。
- 更新しない: `docs/notes/*` の既存記録（履歴）、`develop/document/*.drawio`（構成・ER は変わらない）、`CHANGELOG.md`（リリース時に追記。版番号 v2.6.1 はリリース承認時に確定する）。
- 文書の記述規約: 陳腐化する記載（時制表現・進捗・個別タスクへの言及）を書かない。

#### 3.6 テスト設計と完了条件

**テストケース一覧（自然言語）**

T-DOC（項目 1。テストコードは無し）
1. `grep -n "Gate" CONTRIBUTING.md` の結果が Gate 1 と Gate 2 のみで、「Gate 3」「6 ステップ」が残らない。
2. 列挙したステップの数と各ステップの Gate の割り当てが workflow.md と一致する。

T-CI（項目 2）
1. actionlint が通る（ラベル `fundanalyzer` が未知という指摘のみ許容）。
2. `ci` ジョブと `release` ジョブの checkout の版が同じである。
3. （リリース時）`release` ジョブの checkout が `fetch-depth: 0` で通り、main・タグ・develop への push が成功する。ローカルでは確認できない。

T-SEED（項目 3）
1. 3 つの Playwright テストが、`view_filter_setting.corporate_size` の更新後に通り、基準画像は撮り直さずに差分比率が 0.1% 以内である。
2. `corporate_size` を小さい値（例 1）に更新した場合に index が空になる（更新が効いていることの負のテスト。手元での一度の実行）。
3. `app.config.view.corporate.size` を指定していない状態で、設定の読み込みが失敗しない（死んだ設定の削除による副作用が無い）。
4. D1 の決定に応じ、dev の起動で Flyway の全マイグレーション（新しい dataset を含む）が適用され、`/v3/index`・`/v3/analysis` が seed の行を表示する。本番の `spring.flyway.locations` に dataset が含まれないことを設定の読み取りで確認する。

T-ZIP（項目 5）
1. 通常の zip（日本語のファイル名・サブディレクトリを含む）が従来どおり展開される。
2. `../evil.txt` を含む zip は例外になり、展開先の外にファイルが作られない。
3. 絶対パス（`/tmp/x`、`C:\x`）を名前に持つエントリが拒否される。
4. 拒否した場合、最終名の展開ディレクトリが残らない。
5. 展開先の直下に収まる `a/../b.txt`（正規化すると配下に収まる名前）の扱いが仕様どおり（許可する）であることを確認する。

T-DL（項目 4）
1. `copyFile` が途中で `IOException` を投げても、最終名の zip が残らず、`.part` も残らない。
2. 再試行で 2 回目に全量が書かれると、最終名の zip が完全な内容で存在する。
3. 最終名の zip が存在する場合は再取得せず成功とする（既存の冪等性）。
4. `.part` が残っている状態で取得すると、上書きして成功し、最終名へ移る。
5. MockWebServer で本文の途中を切断すると、欠けた zip が「取得済み」にならない（`downloaded` が `DONE` にならない）。
6. 壊れた zip（途中で切れた zip）の解凍が `IOException` になり、最終名の展開ディレクトリが残らず、一時ディレクトリも残らない。
7. 完全な zip の解凍が従来どおり成功し、最終名のディレクトリに展開される。
8. 起動時の掃除が、`.part` と `.tmp` だけを消し、最終名のファイル・ディレクトリを消さない。
9. （D2-A の場合）`downloaded=DONE` かつ `decoded=NOT_YET` の書類が再解凍され `DONE` になる。zip が無ければ `downloaded` が `NOT_YET` に戻る。`decoded=ERROR` は自動で再試行されない。
10. `ScrapingInteractor` の解凍失敗時に `decoded=ERROR` となる既存の挙動が保たれる。
11. 既存のテスト（`EdinetClientTest`、`FileOperatorTest`、`ScrapingInteractorTest`、`DocumentInteractorTest`）が、同じ断言のまま通る。

T-PERF（項目 6）
1. 対象企業数 N を 1・1,000 と変えても、`findAllTargetCompanies` が `industryDao.selectAll()` を呼ぶ回数が 1 回以下である（修正前は N に比例して増えることを、同じテストで先に確認する）。
2. `industryIdByCode4`・`targetCode4Set` を続けて呼んでも、`findAllTargetCompanies` が 1 回しか実行されない（キャッシュ・使い回しが効く。プロキシ依存の方式を採る場合は Spring コンテキスト付きテストで確認）。
3. `findGrahamIndustryZScore` を 2 回呼んでも、valuation_view の `selectAll` が 1 回である。
4. 既存の計算結果が変わらない（`CompanySpecificationTest`、`IndustrySpecificationTest`、`ViewValuationInteractorTest` の既存ケース、`/v3/corporate`・`/v3/analysis` の MockMvc のレンダリング）。
5. Playwright の基準画像 20 枚が差分比率 0.1% 以内で通る（画面の出力が変わらない）。
6. キャッシュが空のとき、5 分の TTL を過ぎた後でも、返す値が TTL 前と同じである。
7. （リリース後の本番で読み取り）修正前後の `http.server.requests`・`cache.gets` の比較（D3 の基準）。

T-DEP（項目 7）
1. `dependabot.yml` が SchemaStore の dependabot-2.0 スキーマに適合する（採用する場合）。
2. 3 つのエコシステムが指定され、`directory`・`target-branch`・`schedule.interval` が設計どおりである（`directory` が実在するパス）。
3. （D7 の有効化後に確認。ローカルでは確認できない）Insights の Dependabot の画面に構文エラーが無い。PR の向き先が develop で、prefix・グルーピングが設計どおり。セキュリティ更新が main 向けのままであること。

**完了条件**
- 機能要件:
  1. CONTRIBUTING.md が 5 ステップ・Gate 1 / 2 で、正本（workflow.md、human-checkpoints.md）と一致している。
  2. release ジョブの `actions/checkout` が v7 で、`ci` ジョブと同じ版である。
  3. Playwright 3 テストが `view_filter_setting` の更新で日付に依存せず通り、効いていない `app.config.view.corporate.size` の指定と設定が削除されている。D1 の決定内容が反映されている。
  4. 書類の zip が一時ファイルを経由して最終名に移り、欠けた zip が「取得済み」にならない。解凍も一時ディレクトリを経由する。D2 の決定内容が反映されている。
  5. 展開先の外へ出る zip エントリが拒否される。
  6. 全社ループの中での業種テーブルの繰り返し SELECT が解消し、`@Cacheable` の自己呼び出しによる無効化が解消している。返す値は変わらない。
  7. `.github/dependabot.yml` が追加され、D4〜D8 の決定内容が反映されている。
- テスト要件:
  1. T-DOC・T-CI・T-SEED・T-ZIP・T-DL・T-PERF・T-DEP（ローカルで実行できるもの）が実装され通る。
  2. C1〜C4 を満たす（全件成功、ビルド、静的解析、Playwright 基準画像）。
  3. T-PERF 1・2・3 の「修正前に失敗することの確認」が証跡に残っている。
  4. 本番でしか確かめられない項目（T-CI 3、T-PERF 7、T-DEP 3、実際の接続断）は、リリース時・リリース後の確認項目として別に整理され、確認した結果と未確認の点が区別して記録されている。
- ドキュメント要件: 3.5 の更新がすべて反映されている。文書に陳腐化する記載が無い。
- **スコープ外**:
  - 項目 6 の次点の原因（z スコアの全社再計算以外の重複取得、`stock_price` の全件 `GROUP BY`、財務諸表値取得の N+1 など）の修正。修正後の計測で残存が確認された場合に、別タスクとして起票する。
  - キャッシュの TTL の延長、起動時のウォームアップ、SQL の 1 本化。
  - D1 の案 A（日付を動的にずらす仕組み）と Playwright の基準画像の運用変更。
  - `pipeline.yml` への `pull_request` トリガーの追加（D5 の推奨では別タスク）。
  - 過去に固定された書類（`decoded=NOT_YET` / `ERROR`）の本番 DB の一括修復。
  - Spring Boot 4.2 以降への更新、依存ライブラリの個別の更新（Dependabot が出す PR の内容の取り込み）。
  - 既存の `dependabot/*` ブランチの実際のクローズ・再作成（D6 の決定内容は文書化まで。GitHub 上の操作は承認者の指示で行う）。
  - 画面の新規機能・仕様変更、業務ロジックの変更。
  - 本番リリースと本番での動作確認（Gate 2 合格後に別途承認を得て実施する）。

#### 3.7 リリースの概略（v2.6.1。詳細はリリース直前の承認時に確定する）
前提: Gate 2 合格。リリース直前に、手順・ロールバック・確認項目を示して別途承認を得る。
1. リリース前: 本番の読み取りで、項目 6 の修正前の値（`http.server.requests`・`cache.gets`）を記録する。`version` 空欄の「CI のみ」実行でテストが通ることを確認する（ただし `release` ジョブは通らない）。
2. リリース: `pipeline.yml` の release ジョブ（main へのマージ・タグ・ビルド・差し替え）。DB のスキーマ変更は無いため、DB のバックアップは通常の運用の範囲でよいか、承認時に判断する。
3. リリース後の確認（読み取り中心）: ヘルス、画面 5 種の表示、`/v3/corporate`・`/v3/analysis` の所要時間と `cache.gets`、書類取得のログ（`.part` の残存が無いこと）。
4. 失敗時: JAR を戻す。git 側（main・タグ・develop）の戻し方は親タスクの記録（3.7）に従い、`force` を伴う操作はその時点でユーザーの承認を得る。
5. 本記録の「Gate 2 の依頼」時に、項目 2 の `release` ジョブの検証がリリース時にしか行えない点を、確認してほしい観点として明示する。

#### 3.8 推測・未計測・確認できなかった点
| # | 事項 | 区分 | 確かめる時点 | 手段 |
|---|---|---|---|---|
| 1 | 上場企業数 N（company.code 非 null）、1 クエリあたりの実測時間、秒数の内訳 | 未計測 | 修正前の記録（リリース前）、修正後の比較 | 本番の読み取り（`http.server.requests`、`cache.gets`、Zipkin） |
| 2 | 項目 6 の次点の原因（2〜6）の寄与 | 推測 | 修正 1〜4 の後の計測 | 同上 |
| 3 | `GET /v3/analysis` を 5 分以内に 2 回続けて呼ぶと 2 回目が速い | 推測 | リリース後 | 本番の読み取り |
| 4 | 本番のサーキットブレーカー統計の nikkei・minkabu 各 10 件の由来 | 推測 | 必要に応じて | アクセスログ、スケジューラの開始ログ |
| 5 | 過去に固定された書類（`decoded=NOT_YET` / `ERROR`）の件数 | 確認できなかった | リリース承認時 | 本番 DB の読み取り |
| 6 | 管理 API・スケジューラ側に、書類の状態を戻す処理が無いか | 確認できなかった | 着手時 | grep（`downloaded` / `decoded` の更新箇所） |
| 7 | 項目 4 の失敗パターン P1〜P4 の再現 | 未実施（机上追跡のみ） | 実装時 | MockWebServer の切断、単体テスト |
| 8 | `Files.move(..., ATOMIC_MOVE)` が本番の Windows のボリュームで使えるか | 確認できなかった | 実装時・リリース後 | 同一ディレクトリ内の移動で成立することの確認 |
| 9 | `actions/checkout@v7` の入力仕様（`fetch-depth`・認証保持） | 確認できなかった | 着手時 | 公式 README・release notes |
| 10 | `release` ジョブが v7 で動くこと | ローカルでは確認不可 | リリース時 | 実際のリリース |
| 11 | 日付を進めた状態での Playwright 基準画像の失敗 | 推測 | （実行しない） | `corporate_size` を小さくした負のテストで代替 |
| 12 | `/v3/corporate` の前後ナビが filter 後の一覧に依存するか、`edinet-list-detail` の期間絞り込み、`BacktestInteractor` の日付依存 | 確認できなかった | 項目 3 の着手時 | コード読解 |
| 13 | Dependabot の設定ファイルが既定ブランチに必要か、有効化の時期 | 確認できなかった（一般には必要と考えられる） | 有効化後 | 公式文書の該当箇所、実機 |
| 14 | 既存の `dependabot/*` ブランチの向き先・PR の状態、GitHub 設定でのセキュリティ更新の有効状態 | 確認できなかった | D6 の実施時 | GitHub の画面・`gh` の読み取り |
| 15 | `cooldown`・`groups`・`labels` が想定どおり動くか、ラベルの事前作成の要否 | 確認できなかった | 有効化後 | Dependabot の画面 |
| 16 | 修正 1〜4 による SELECT 回数の削減が、本番の応答時間を基準まで下げるか | 推測 | リリース後 | 本番の読み取り |

#### 3.9 調査結果の補足
- 項目 3: 親タスクの段階 8 の記録は「corporate.size も大きくした」として予防できているとしていたが、実際には読むコードが無く効いていない。本タスクの項目 3a で是正する。
- 項目 6: 調査で挙げた件数（約 3,900 社、約 31,000 クエリ）は机上の見積もりで、本記録でも未計測として扱う。
- 項目 7: Dependabot の設定は、調査時点の公式ドキュメントのキー名に基づく。着手時にもう一度公式のオプション一覧で確認する。

### ステップ 4: 実行サイクル
実装順序は 3.1 のとおり（①〜⑦）。各項目の最初に、失敗するテストまたは特性化テストを書く（TDD。項目 1・2・7 はテストコードを伴わない）。既存テストの変更は、項目 3a（Playwright 3 テストの設定）と項目 4（`EdinetClientTest`・`FileOperatorTest` に一時ファイル方式の期待値を追加する際）に限り、変更前と同じ断言が保たれていることを計画担当が確認する。実装は Gate 1 合格後に開始する。

#### 実績（2026-11-29、実装担当）
| 項目 | 実施内容 | 失敗の確認（TDD） | 結果 |
|---|---|---|---|
| 0 | Gate 1 の合格と D1〜D9 の決定を本記録（.md・.html）へ記録 | - | 済 |
| 1 | `CONTRIBUTING.md` を 5 ステップ・Gate 1 / 2 に変更。`grep "Gate"` は Gate 1・Gate 2 のみ | - | 済 |
| 2 | release ジョブの checkout を v7 へ。`action.yml`（v7）で `fetch-depth`・`persist-credentials` の既定が従来と同じ意味であることを確認し、`persist-credentials: true` を明示。actionlint の指摘はラベル `fundanalyzer` が未知という 1 件のみ | - | 済（release ジョブの実行はリリース時のみ確認可） |
| 3 | Playwright 3 テストに `view_filter_setting.corporate_size` の更新（`@BeforeEach`）と復元（`@AfterEach`）を追加し、効いていない `app.config.view.corporate.size` の指定と yml 設定を削除。D1=B として `application-dev.yml` の `edinet-list.size`・`ranking-exclude-days` を 100000 に拡大し、`db/dataset/V1.0.5__dev_widen_corporate_size.sql` を追加 | 更新値を 1 にして `MobileScreenshotRegressionTest` を実行し、20 件中 4 件が失敗（更新が効く） | 済。Playwright 36 件成功、基準画像の変更なし |
| 5 | `FileOperator.decodeZipFile` で展開先の外へ出る名前（`../`、絶対パス、ドライブ文字、バックスラッシュ区切りの遡り）を拒否。ディレクトリエントリはディレクトリとして作成する | 新規 7 件中 6 件が失敗 | 済 |
| 4 | zip を `.part` へ書き、Content-Length と一致を確かめてから最終名へアトミックに移す。解凍は `.tmp` へ展開してから移す。起動時（`ApplicationReadyEvent`）に `*.zip.part` と `*.tmp` を削除。D2=A として `downloaded=DONE` かつ `decoded=NOT_YET` の書類を `ScrapingUseCase.decode` で再解凍し、zip が無ければ `downloaded` を `NOT_YET` に戻して再取得 | `EdinetClientTest` の新規 4 件中 3 件が失敗。途中切断が例外にならず、欠けた zip が成功扱いになる（P1 の再現）。このため Content-Length の照合を追加した。`FileOperator`・`ScrapingInteractor`・`DocumentInteractor` の新規テストは実装の後に書いた（修正前の失敗は未確認） | 済 |
| 6 | `findAllTargetCompanies` が業種一覧を 1 回だけ取得し、取得済みの一覧を `IndustrySpecification` の新しいオーバーロードへ渡す。`isTarget`・`isNetAssetModel` は 1 回の呼び出しで 1 回だけ取得。`industryIdByCode4`・`targetCode4Set`・`findGrahamIndustryZScore`・`SubjectSpecification` の科目別取得に `@Cacheable` を付与 | 新規 6 件（`TargetCompanyQueryCountTest`・`GrahamZScoreCacheTest`）が修正前に 6 件とも失敗 | 済。Playwright 36 件成功 |
| 7 | `.github/dependabot.yml` を追加（設計書の設定案どおり）、`CONTRIBUTING.md` に運用と既存ブランチの整理手順を記載。`CLAUDE.md` に `@Cacheable` の自己呼び出しの注意を追記 | - | 済（スキーマの完全な検証は未実施。SchemaStore のスキーマに対象キーが存在することと YAML の構文のみ確認） |

**既存テストの変更と理由**
- `CompanySpecificationTest` の `onlyLivedAndTarget`（2 件）: `findAllTargetCompanies` が業種一覧を取得済みの一覧として `convertFromIdToName(id, 一覧)`・`isTarget(id, 一覧)` へ渡す形に変わったため、モックのスタブを同オーバーロードへ変更した。断言（存続中かつ対象業種の企業のみが返る）は変えていない。
- Playwright 3 テスト: 項目 3a のとおり設定上書きを DB の更新へ置き換えた。断言と基準画像は変えていない。

**設計から外れた点**
- T-PERF 2: `industryIdByCode4` と `targetCode4Set` は内部で `inquiryAllTargetCompanies` を同一クラス内から呼ぶため、2 メソッドを続けて呼ぶと対象企業の取得は 1 回ではなくメソッドごとに 1 回（計 2 回）になる。社数には依存しない。1 回にするには別 Bean への分離か自己参照が要り、D9 の「必要な箇所にだけ B」の範囲を超えるため採らなかった。
- 項目 4: 設計に無い Content-Length の照合を加えた。MockWebServer で本文を途中切断すると、JDK 側が例外にせず短い本文で EOF になり、欠けた zip が成功扱いになったため。
- 項目 4 の起動時の掃除は `FileOperator` に置いた（新しい Bean は作っていない）。

#### 追加の修正（独立レビューの指摘への対応）
| 件 | 原因 | 直した内容 | 失敗の確認（TDD） | コミット |
|---|---|---|---|---|
| 解凍の上書き | 企業一覧の取り込み（`CompanyInteractor`）は展開先に企業一覧のディレクトリを指定し、その配下に入力の zip（`company/zip`）がある。項目 4 の実装が展開先を丸ごと削除してから一時ディレクトリを移していたため、取り込みのたびに配下が消えた | 展開先は削除しない。展開先が無ければ一時ディレクトリをそのまま移し、あれば内容だけを上書きで移す（zip に含まれないものには触れない）。一時ディレクトリは展開先の外（同じ親）に作る。アトミックな移動に失敗したときは通常の移動、ファイル単位の移動の順に切り替え、失敗時は一時物を残さない。起動時の掃除は「年/月/提出日」の直下の一時物に限る | 新規 10 件中 6 件が失敗 | `f6eaaa93` |
| A | `copyFile` の IO 起因の失敗が最終的に `isRetry=false` の例外になり、`downloaded=ERROR` で固定された | `ResourceAccessException` 起因（途中切断、書き込み・移動の失敗、通信タイムアウトを含む）は `isRetry=true`（`HALF_WAY`）にする。HTTP 4xx など恒久的な失敗と、サーキットブレーカーに記録する例外の種類は変えない | 新規 3 件中 2 件が失敗 | `0a114fdf` |
| C | `.zip.part` と `.tmp` が書類ごとの固定名で、同じ書類の同時処理が互いの一時物を消しうる | 一時名を一意にする（`<名前>.<数字>.tmp`、`<書類>.zip.<数字>.part`）。起動時の掃除はこの名前に厳密に限る | 変更・新規のうち 4 件が失敗 | `5ad6c676` |
| B | (1) 移動が Windows でほかのプロセスに掴まれると失敗しうる (2) `ScrapingInteractor` が `IOException` しか捕まえず、`RuntimeException` で状態が変わらないまま伝播し、同じ提出日の残りが止まる | (1) `AccessDeniedException` を 200 ミリ秒間隔で 3 回までやり直し、続けて失敗したときは `FundanalyzerTransientFileException` を投げ、`decoded` を `NOT_YET` のまま残す（D2 の再解凍経路で再試行）。壊れた zip は従来どおり `ERROR` (2) `RuntimeException` も捕まえ、その書類だけ `ERROR` にして続行 | 新規 7 件中 6 件が失敗（残り 1 件はテストの zip を修正） | `6fe32a0b` |
| D | 起動時の掃除が 1 件の削除失敗でループ全体を止めた | 1 件ずつ失敗を記録して続ける | 新規 1 件が失敗 | `e9da8ba1` |
| E | `IndustrySpecification` の単発版が同一クラスの `inquiryIndustryList()` を呼ぶため `@Cacheable` が効かず、ループの中の呼び出しで繰り返し SELECT していた | `DocumentSpecification.findTargetList`・`removeTargetList`、`CompanySpecification` の `findFavoriteCompanies`・`findStarCompanies`・`upsert`、`DistributionInteractor`、`AnalyzeInteractor.recalculate` が、業種一覧を 1 回取得して取得済み一覧を受け取るオーバーロードを使う（戻り値は変えない）。クエリ回数のテストは Spring のプロキシ（キャッシュ有効）越しで、件数 1 と 300 で比べる | 新規 6 件中 4 件が失敗 | `1a8fc01d` |

追加で `ae32ef91`（一時ファイルの作成先パスの null を扱う。SpotBugs 対応）がある。

**既存テストの変更と理由（追加分）**
- `FileOperatorTest`: 一時名が一意になったため、固定名（`out.tmp`、`docId.zip.part`）の不在を確かめていた断言を、一時名の不在を確かめる形に変更した。展開先の既存ファイルを消さない仕様に合わせ、「残骸がある」ケースの断言を「zip に含まれない既存のファイルは残る」に変更した。
- `EdinetClientTest`: 固定名の `.part` を上書きして使う前提のケースを、固定名の既存ファイルには触れない前提に変更した。
- `CompanySpecificationTest`・`AnalyzeInteractorTest`・`DistributionInteractorTest`: 業種一覧を受け取るオーバーロードに合わせ、モックのスタブを変更した。断言は変えていない。

#### 既知の制約・後続課題
- 再計算や `updateView` の後、`grahamIndustryZScore` などのキャッシュが本番で最長 5 分、古い値を返す（既存の `allValuationView` と同じ性質）。
- zip の展開に総サイズ・件数の上限が無い。→ 解消: [T20261130-zip-extraction-limits.md](T20261130-zip-extraction-limits.md)（総サイズ 500MB・エントリ数 10,000 の既定の上限）。
- Windows の予約名（`NUL` など）のエントリと、ルート自身を指すエントリの扱いは、設計・テストの対象にしていない。
- 旧版（本修正より前）の途中切れの zip や、部分展開のディレクトリが最終名で残っている場合の移行用の整合チェックは無い。残っていれば「取得済み」「解凍済み」と扱われる。
- chunked 応答の途中切れの検出は、ストリーム側の例外に依存する（Content-Length の照合は長さの分かる応答のみ）。
- 通信タイムアウトなど `ResourceAccessException` 起因の失敗も `HALF_WAY`（再試行）になる。継続して失敗する書類は、実行のたびに再試行される。 → 再試行が有限である根拠（定時処理の再訪は最大 31 回）: [T20261130-zip-extraction-limits.md](T20261130-zip-extraction-limits.md)。
- `industryIdByCode4` と `targetCode4Set` は、続けて呼ぶと対象企業の取得がメソッドごとに 1 回ずつ走る（社数には依存しない）。

#### 検証結果
- `./mvnw -B clean test -DexcludedGroups=playwright`: `Tests run: 1149, Failures: 0, Errors: 0, Skipped: 0`、`BUILD SUCCESS`（追加の修正の後。それ以前は 1122）
- `./mvnw -B test -Dtest='MobileScreenshotRegressionTest,ComputedStyleRegressionTest,Phase8ScreenSnapshotTest' -DexcludedGroups=`: `Tests run: 36, Failures: 0, Errors: 0, Skipped: 0`、`BUILD SUCCESS`（項目 3 の後と項目 6 の後の 2 回）
- `./mvnw -B clean package -DskipTests`: `BUILD SUCCESS`
- `./mvnw checkstyle:check`: 着手前 4143、最終 4138（追加したコードの指摘は別コミットで解消）
- SpotBugs（`./mvnw -B test spotbugs:spotbugs -DexcludedGroups=playwright` の後の `<BugInstance` の数）: 着手前 177、最終 178。増えたのは `CompanyInteractor`・`DocumentInteractor`・`ScrapingInteractor` の `EI_EXPOSE_REP2`（コンストラクタ引数の保持。既存の同種指摘 150 件超と同じ種類）が 3、減ったのは `FileOperator` の `RV_RETURN_VALUE_IGNORED_BAD_PRACTICE` が 2。
- 実施していない確認: 実際の接続断（本番 EDINET）、`release` ジョブ、Dependabot の有効化後の挙動、本番での応答時間（D3 の基準）、項目 6 の SELECT 回数の本番での確認。

### ステップ 5: 多軸検証
5 観点（コード品質 / テスト構造品質 / 機能完全性 / セキュリティ / ドキュメント整合性）で、実装後に確認する。

### コミット・検証履歴
ブランチ `feature/post-modernize-followups`（基点 `7217a731`）。push は未実施。

| ハッシュ | 内容 |
|---|---|
| `2bbc517d` | docs(notes): Gate 1 の合格と決定事項 D1〜D9 を記録する（項目 0） |
| `b5127c00` | docs: CONTRIBUTING の開発フローを 5 ステップ・Gate 1 / 2 に改める（項目 1） |
| `fff85468` | ci: release ジョブの actions/checkout を CI ジョブと同じ v7 にそろえる（項目 2） |
| `d30aa367` | test: Playwright テストの表示期間を view_filter_setting の更新で広げ、dev の表示期間を拡大する（項目 3） |
| `964cd24b` | fix: zip 展開で展開先の外へ出るエントリを拒否する（項目 5） |
| `4cc4bf27` | fix: 書類のダウンロードと解凍を一時ファイル経由にし、解凍が止まった書類を再解凍する（項目 4） |
| `709492a8` | perf: 全社ループで業種テーブルを繰り返し読まないようにし、対象企業・科目・zスコアを使い回す（項目 6） |
| `74147777` | ci: Dependabot の設定を追加し、運用手順を CONTRIBUTING に記す（項目 7） |
| `2457de39` | style: 追加したコードの Checkstyle 指摘を解消する |
| `b5640aeb` | fix: FileOperator のパス操作で null になりうる戻り値を扱う |
| `f6eaaa93` | fix: 解凍で既存の展開先を削除せず、展開した内容だけを移す |
| `0a114fdf` | fix: ダウンロードの一時的な IO 失敗を再試行できる状態に残す（A） |
| `5ad6c676` | fix: 一時ファイル・一時ディレクトリの名前を一意にし、起動時の掃除をその名前に限る（C） |
| `6fe32a0b` | fix: 解凍後の移動の一時的な失敗を再試行し、解凍の RuntimeException は書類単位の ERROR にする（B） |
| `e9da8ba1` | fix: 起動時の掃除で 1 件の削除失敗を記録して続ける（D） |
| `1a8fc01d` | perf: ループから業種を引く箇所で取得済みの業種一覧を使う（E） |
| `ae32ef91` | fix: 一時ファイルの作成先パスの null を扱う |

検証結果は「ステップ 4: 実行サイクル」の「検証結果」を参照。

</details>

---

## 添付ファイル参照（該当時のみ）
`T20261129-post-modernize-followups-attachments/` 配下に、修正前後のテスト結果・本番の読み取り結果を置く場合に作成する。

- [v2.6.1 本番リリースの結果](T20261129-post-modernize-followups-attachments/release-result-2.6.1.md)（経過、スモーク確認、画面の応答時間、外部通信を伴う確認）

## 差し戻し対応履歴（該当時のみ）

### 2026-11-30 リリースのヘルスチェック失敗と自動ロールバック

- **事象**: v2.6.1 の本番リリースで、ヘルスチェック（約 2 分）に間に合わず自動ロールバックになった。起動のログに「Started」が出てから `/actuator/health` が 200 を返すまで 503 が続いた。
- **原因**: `FileOperator.removeTemporaryFiles()` が `@EventListener(ApplicationReadyEvent.class)` の中で、書類ディレクトリ（`app.settings.file.path.edinet` と `decode`）を `Files.walk` で同期的に走査していた。Spring Boot は `ApplicationReadyEvent` のリスナーが全部終わってから `ReadinessState.ACCEPTING_TRAFFIC` を発行するため、走査が終わるまで health が 503 になる。本番は 9 年分のファイルがあり、走査が 2 分を超えた。60 万ファイルの擬似ツリーでは、手元の SSD でも 11 秒の 503 が出た（空のツリーでは 0 秒）。
- **直した内容**:
  - リスナーは、名前を付けた仮想スレッド（`temporary-file-cleanup`）を起こしてすぐ戻る。走査と削除はそのスレッドで行い、失敗しても WARN を記録するだけで、起動にも health にも影響しない。`@Async` ではなく独自の仮想スレッドを選んだ。`@Async` は `applicationTaskExecutor` の同時実行数の枠（50）を使い、Hikari の最大プールに合わせたその枠から掃除の分を食う。スレッド名も付けられない。スケジューラの直列実行（`task.scheduling.simple.concurrency-limit: 1`）は別の executor なので、どちらの方式でも影響しない。
  - 削除するのは、最終更新時刻が `FileOperator` の生成時刻（起動時）より前の一時物だけにした。掃除が裏で数分かかる間に、定時処理が作った進行中の一時ファイル・一時ディレクトリを巻き込まない。
  - 走査の範囲（深さ 4、`年/月/提出日/名前`）と、この処理が作る名前に厳密に限る判定は変えていない。
- **テスト**: リスナーが掃除の完了を待たずに戻ること、別スレッドで実行されること、非同期でも最終的に削除されること、起動時刻より新しい一時物は残り古い一時物は消えること、掃除の中の例外が呼び出し側へ伝わらないこと（以上 `FileOperatorTest`）、Spring コンテキストで掃除が終わっていなくても `ReadinessState` が `ACCEPTING_TRAFFIC` になること（`StartupReadinessIntegrationTest`）を追加した。
- **再発を防ぐ確認方法**: リリース前に、書類ディレクトリと同程度の大きさのディレクトリ（`年/月/提出日/` の構造で数十万ファイル）を `app.settings.file.path.edinet` と `decode` に指して起動し、「Started」のログから `/actuator/health` が 200 になるまでの時間を測る。掃除の走査の長さに依存せず、ほぼ 0 秒であること。

## 更新履歴
| 日付 | 概要 |
|---|---|
| 2026-11-29 | 初版（Gate 1 依頼）。7 項目の設計、判断してほしい事項 D1〜D9、テスト設計、完了条件、スコープ外 |
| 2026-11-29 | Gate 1 合格を記録。ステップ 4 の実績とコミット・検証履歴を記入 |
| 2026-11-29 | 解凍の上書き不具合と独立レビュー指摘 A〜E の修正、既知の制約・後続課題を記入 |
| 2026-11-30 | 差し戻し対応履歴を追記（起動時の掃除が起動完了を待たせた不具合の修正） |
| 2026-11-30 | v2.6.1 本番リリースの結果を添付 |
