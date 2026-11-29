# T20261130 — zip 展開の上限（展開後の総サイズとエントリ数）

## タスク要約（1 行）
`FileOperator` の zip 展開に上限が無く、巨大・大量エントリの zip でディスクを使い切りうる問題を、展開しながら「展開後の総サイズ」と「エントリ数」を数えて超過時に展開を中止する形で解消する（再試行の上限はコードを足さず、有限である根拠を文書化する）。

## Gate 進捗 早見表
| Gate | 状態 | 承認者 | 回答日 |
|---|---|---|---|
| Gate 1: 設計の承認 | 合格 | iori-oiso | 2026-11-30 |
| Gate 2: 最終確認   | 合格 | iori-oiso | 2026-11-30 |

## 影響範囲タイプ 早見
- 参照層: 該当（`FileOperator` のフィールド 2 つと展開ループ、新しい例外型 1 つ。`decodeZipFile` のシグネチャは変えない）
- 状態層: 該当なし（`decoded` の値・遷移は変えない。上限超過は既存の `IOException` の経路で `ERROR` になる）
- データ層: 該当なし（スキーマ・マイグレーション・既存データは変えない）
- インフラ影響: 設定キーの追加（共通の `application.yml` のみ）。ディスク使用量の上限が下がる方向の変更で、他は該当なし

## 関連
- 着手日: 2026-11-30 / 完了日: - / 担当: AI エージェント（計画・実装・検証）
- ブランチ: `feature/zip-extraction-limits`
- 設計元: [T20261129-post-modernize-followups.md](T20261129-post-modernize-followups.md)「既知の制約・後続課題」の「zip の展開に総サイズ・件数の上限が無い」
- 並走する記録: [T20261129-empty-db-baseline.md](T20261129-empty-db-baseline.md)

---

## Gate 1: 設計の承認

### レビュアー向けサマリ
- **判断してほしいこと**: 展開の上限の判定項目・既定値・超過時の扱い・再試行の扱い。
- **重要な変更ポイント**:
  1. 展開しながら数え、「展開後の総サイズ」と「エントリ数（ディレクトリも数える）」の 2 項目で判定する。圧縮率と 1 エントリごとの上限は入れない。
  2. 既定値は総サイズ 524,288,000 バイト（500MB）、エントリ数 10,000。`app.config.scraping.decode-limit.*` で変えられる。
  3. 超過で展開を中止し、`FundanalyzerZipLimitException`（`IOException` の子。`FundanalyzerTransientFileException` とは別系統）を投げる。
  4. 書類は `decoded=ERROR` になり再試行されない。企業一覧は従来どおりエラーとして記録され、既存データのまま。
  5. 再試行の上限はコードを足さず、有限である根拠を文書化する。
- **確認してほしい観点**: 既定値の余裕、企業一覧の挙動を変えないこと、再試行の根拠。

### 重点観点
- 影響範囲分析（参照層 / 状態層 / データ層）の網羅
- 三本柱（テスト戦略 / セキュリティ方針 / ドキュメント計画）の確認・更新
- スコープ確定（コア / 後回し / 対象外）
- 依存追加判断: 依存を追加しない
- 完了条件

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-30 |
| 回答日 | 2026-11-30 |
| **結論** | **合格** |
| **コメント** | 判定は総サイズとエントリ数の 2 項目。既定値は 500MB・10,000 件で設定キーから変える。超過は新しい例外で中止し、書類は `decoded=ERROR`、企業一覧は従来どおり。再試行の上限はコードを追加せず根拠を文書化する |

---

## Gate 2: 最終確認

### レビュアー向けサマリ
- **判断してほしいこと**: 実装と検証の結果を見て、develop へのマージに進めてよいか。
- **重要な変更ポイント**:
  1. `FileOperator.extract` が読んだ量とエントリ数を数え、超過時に `FundanalyzerZipLimitException` を投げる（`FileOperator.java:166-211`）。
  2. 設定キー `app.config.scraping.decode-limit.max-total-bytes` / `max-entries` を `application.yml` に置く。prod でも効くことを設定の読みで確かめた。
  3. 一時ディレクトリは既存の失敗処理で消え、既存の展開先は変わらない。
- **確認してほしい観点**:
  1. 既定値（500MB・10,000 件）が過去の年の書類にも十分か（過去の年は未調査）。
  2. 総サイズの上限は zip 1 つあたりで、同時展開の分は掛け算になる（制約を参照）。

### 重点観点
- 差分レビュー（`FileOperator`、新しい例外、設定、テスト）
- 動作確認結果（自動テストのみ。実環境での展開は未実施）
- 副次影響（企業一覧の取り込み、書類の `ERROR` 固定）
- ドキュメント整合性（`CLAUDE.md` の設定キー、既知の制約の更新）

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-30 |
| 回答日 | 2026-11-30 |
| **結論** | **合格** |
| **コメント** | 合格。v2.6.1 として本番へリリースする |

---

<details>
<summary>AI 作業ログ（ステップ 1〜5 の詳細・通常時は折りたたみ）</summary>

凡例: [確認] = コードまたは実測で確かめた。[推測] = 推論。[未確認] = 確かめていない。パスは `src/main/java/github/com/ioridazo/fundanalyzer/` を `…/` と略す。

### ステップ 1: 把握・整理
- 展開は `FileOperator.decodeZipFile`（`…/client/file/FileOperator.java`）が一時ディレクトリへ `extract` し、成功後に展開先へ移す。失敗時は一時ディレクトリを消し、展開先は変えない [確認]。上限の判定を `extract` のループに入れれば、掃除は既存の仕組みに乗る。
- `ZipEntry.getSize()` は `ZipInputStream` では `-1` のことがあり、宣言値は偽れる。判定は実際に読んだ量で行う [確認: テストで宣言なし・偽装の両方を確かめた]。
- 呼び出し元は 2 つ。書類は `ScrapingInteractor`（`…/domain/interactor/ScrapingInteractor.java:109`、`:160`）で、`IOException | RuntimeException` を `handleDecodeFailure` に流し `decoded=ERROR` にする（`:136-137`）。`FundanalyzerTransientFileException` だけは `ERROR` にしない（`:134-135`）。企業一覧は `CompanyInteractor.importCompanyInfo`（`…/domain/interactor/CompanyInteractor.java:97-101`）が `IOException` を `FundanalyzerFileException` に包んで投げ、`CompanyScheduler` がシステムイベントに ERROR を記録する [確認]。したがって新しい例外は `IOException` の子にするだけで、両方の呼び出し元は変更不要。
- `decoded=ERROR` の書類は `DocumentInteractor.downloadIfNeeded`（`…/domain/interactor/DocumentInteractor.java:509-538`）のどの分岐にも当たらず、再試行されない [確認。既存テスト `downloaded_decodeError_notRetried` が固定]。上限を後から上げても、すでに `ERROR` になった書類は自動では復旧しない。

### ステップ 2: プロトタイピング
該当なし（外から見える画面の変更が無い）。

### ステップ 3: 設計（影響設計＋テスト設計）
#### 3.1 上限値の根拠（本番の実測。読み取りのみ）
- 2026 年の書類 zip 7,939 件: 最大 5.7MB、99% が 2.5MB 以下。
- 2026 年 9〜10 月に展開した 2,989 件: 展開後の総サイズは最大 36MB・99% が 12.4MB 以下・中央値 2MB。エントリ数は最大 135・99% が 62 以下。1 ファイルの最大は 11.7MB。
- 企業一覧: zip 約 0.6MB・CSV 2.3MB。
- 既定の 500MB は実測の最大（36MB）の約 14 倍、10,000 件は最大（135 件）の約 74 倍で、正常な書類を誤って止めない余裕を取りつつ、異常な zip を止める水準とした。

#### 3.2 再試行が有限である根拠（コードは追加しない）
- 定時処理: `AnalysisScheduler.analysisScheduler`（`…/web/scheduler/AnalysisScheduler.java:64-75`）は毎時 0 分に起動し、`app.scheduler.hour.analysis`（既定 2）の時刻だけ実行するので、**1 日 1 回**。範囲は `今日 - past-days` から `今日`（`application.yml:282`、`application-prod.yml:174` とも 30）。
- `AnalysisService.executeAllMain`（`…/domain/service/AnalysisService.java:68-74`）はその範囲の各日（両端を含む 31 日分）に `allProcess` を呼ぶ。提出日 d の書類は、実行日が `[d, d+30]` の間だけ範囲に入る。よって**定時処理が同じ書類を再訪する回数は最大 31 回**で、範囲を過ぎれば自然に止まる [確認]。
- 取得の 1 回の中でも、`EdinetClient.acquisition`（`…/client/edinet/EdinetClient.java:237-242`）は `retryEdinet` の `RetryTemplate` で包まれる。`retryEdinet` は `AppConfig.java:118-125` で `max-attempts` と `back-off` から作られ、本番は `max-attempts: 6`・`back-off: 30s`（`application-prod.yml:111-112`）。したがって失敗し続ける書類へのリクエストは、再訪 31 回 × 6 試行 = **最大 186 回**になりうる [確認: 上限の算術。どの例外が 6 試行の対象になるかは未確認]。
- 状態の分岐: 取得の一時失敗（`isRetry=true`）は `HALF_WAY`（`ScrapingInteractor.java:129-130`）で再訪の対象。恒久的な失敗（404 など）と、壊れた zip・パストラバーサル・上限超過は 1 回で `ERROR`（`:131-132`、`:136-137`）になり再訪されない。展開後の移動の一時失敗は `decoded=NOT_YET` のまま残り、同じ再訪回数に従う。
- 手動実行（`POST /v1/document/analysis`、`…/web/controller/AnalysisController.java:61-71` → `executePartOfMain`）は日付範囲を利用者が指定でき、**再訪回数の上限が無い**。無限になりうるのは、古い日付範囲を手動で繰り返し指定した場合と `past-days` を大きくした場合だけで、人の操作か設定変更に限られる。

#### 3.3 影響範囲分析
- 参照層: 該当。`FileOperator` に `maxTotalBytes`・`maxEntries`（`FileOperator.java:58`、`:61`。テストからは `limitTo` で差し替える）、新しい `FundanalyzerZipLimitException`。呼び出し元は変えない。
- 状態層: 該当なし。
- データ層: 該当なし。

#### 3.4 三本柱の差分
- テスト戦略: 4.2 に対応表。巨大ファイルは作らず、上限を小さい値にして確かめる。
- セキュリティ方針: zip bomb（CWE-409）への対策。ログには上限の種類・上限値・zip のファイル名（書類 ID）だけを出し、エントリ名は出さない。
- ドキュメント計画: 本記録、`T20261129-post-modernize-followups` の既知の制約、`CLAUDE.md` の設定キー。

#### 3.5 制約
- 総サイズの上限は **zip 1 つあたり**の値。複数の zip が同時に展開されると、その数を掛けた量まで一時的にディスクを使いうる。`@Async` の同時実行数の上限は 50（`application.yml:23`）なので、最悪で 500MB × 50 = 約 25GB。本番の空きは約 730GB（運用側の実測の報告による）なので、使い切る水準ではない [推測: 実際に 50 件が同時に展開される経路かは未確認]。
- 圧縮率と 1 エントリごとの上限は入れない。総サイズの上限で 1 エントリが総量を食い切る場合も止まる。

#### 3.6 テスト設計と完了条件
完了条件: 機能（判定・例外・設定）、テスト（4.2 の全件）、ドキュメント（本記録・既知の制約・`CLAUDE.md`）、スコープ外（3.8）。

#### 3.7 未確認の点
- 過去の年の書類のサイズ・エントリ数（上限値の根拠は 2026 年 9〜10 月の実測のみ）。
- EDINET 向けの再試行設定（`retryEdinet`）が書類取得でどの例外を再試行の対象にするか。`acquisition` が包まれることまでは確認した（`EdinetClient.java:241`）。
- 同時展開の実際の並列度（3.5）。
- 運用側の `release/config/application-prod.yml`（リポジトリに無い。上限を運用で変えるときはここで再定義できる）。

#### 3.8 スコープ外
- 圧縮率・1 エントリごとの上限、ネスト zip の再帰展開（現状も再帰しない）。
- 再試行の回数を数える仕組み（スキーマ変更を伴う）。
- 企業一覧の上限超過時に既存データで続行する挙動（従来どおり例外・ERROR の記録）。

### ステップ 4: 実行サイクル
#### 4.1 実装
- `FileOperator.extract` が、エントリごとに件数を加算して上限と比べ、読んだ長さを総量に加算して上限と比べる。判定は書き込みの直前（`FileOperator.java:180-205`）。上限ちょうどは成功、1 超過で失敗。
- 例外のメッセージは上限の種類・上限値・zip のファイル名のみ（`:213-218`）。
- 設定は `application.yml` の `app.config.scraping.decode-limit.max-total-bytes` / `max-entries`。`@Value` にコード側の既定は付けない（欠けたら起動で失敗）。フィールドの初期値は無制限で、Spring を通さずに生成するテスト用（`limitTo` で差し替える）。

#### 4.2 テスト（Red → Green）
| 観点 | テスト |
|---|---|
| 総サイズ ちょうど／1 超過／単一エントリ | `FileOperatorTest` の「展開の上限」 |
| エントリ数 ちょうど／ディレクトリのみで超過 | 同上 |
| 途中超過で一時物なし・既存不変 | 同上 |
| 宣言サイズ -1／偽装 | 同上（データ記述子の zip、ヘッダ書き換え） |
| 設定値を変えると上限が変わる | 同上 |
| 既定値と prod での注入 | 同上「展開の上限の設定」 |
| 書類で `decoded=ERROR`（download・decode） | `ScrapingInteractorTest` |
| `ERROR` は再試行されない | 既存 `DocumentInteractorTest#downloaded_decodeError_notRetried` |
| 企業一覧で従来どおりの例外・DB 更新なし | `CompanyInteractorTest` |

修正前（上限の判定が無い状態）に失敗したのは 6 件（`FileOperatorTest` の上限系）。ほかの新規テスト（ちょうどで成功、設定値、設定の読み、呼び出し元）は、例外型と設定を先に置いたため修正前も通る。既存テストの変更は無い。

#### 4.3 設計との差
なし。

### ステップ 5: 多軸検証
コード品質・テスト構造・機能完全性・セキュリティ・ドキュメント整合性の観点で、差分を確認する。

### コミット・検証履歴
ブランチ `feature/zip-extraction-limits`。push は未実施。

| ハッシュ | 内容 |
|---|---|
| `ef8fe9d9` | test(file): 上限のテストと設定・例外の足場 |
| `91babb7a` | feat(file): 判定の実装 |
| `ec75ee8f` | refactor(file): 上限のフィールドを private にし、Checkstyle の指摘を増やさない |

検証結果は 4.4 に記す。

#### 4.4 検証結果
- `./mvnw -B clean test -DexcludedGroups=playwright`: `Tests run: 1164, Failures: 0, Errors: 0, Skipped: 0`、`BUILD SUCCESS`（直前の develop は 1149。追加 15 件）
- `./mvnw -B checkstyle:check`: `You have 4141 Checkstyle violations`（着手前 4141、増減なし）
- 実施していない確認: 実環境での展開、過去の年の書類、本番での上限超過の発生有無。

</details>

## 添付ファイル参照（該当時のみ）
なし

## 差し戻し対応履歴（該当時のみ）
なし

## 更新履歴
| 日付 | 概要 |
|---|---|
| 2026-11-30 | 初版。Gate 1 合格を記録。実装・テスト・根拠（上限値、再試行が有限である根拠、制約、未確認の点）を記載し、Gate 2 を依頼 |
