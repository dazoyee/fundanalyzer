# T20261129 — Tailwind 3 互換設定の撤去と Tailwind 4 既定値への移行

## タスク要約（1 行）
Tailwind 3 系の見た目を保つために置いた互換設定（`main.css` の互換スタイルと `theme-v3.css`）を外して Tailwind 4 の既定値へ移し、見た目の変化は受け入れる。ただし外すと機能が壊れるもの（class 方式のダークモード切替、ライト時の入力欄のフォーカス枠線）は外さず Tailwind 4 の正式な書き方に直し、画面回帰の基準画像は撮り直し、3 系の値を固定している `ComputedStyleRegressionTest` は書き換える。

## Gate 進捗 早見表
| Gate | 状態 | 承認者 | 回答日 |
|---|---|---|---|
| Gate 1: 設計の承認 | 合格 | iori-oiso | 2026-11-29 |
| Gate 2: 最終確認   | 合格 | iori-oiso | 2026-11-29 |

## 影響範囲タイプ 早見
- 参照層: 該当（Tailwind のクラス名の置換〔`shadow-sm`・`shadow`・`rounded`、承認者の選択による〕、テストの CSS セレクタ、計算済みスタイルの期待値。詳細は 3.6）
- 状態層: 該当なし（ステータス値・遷移ルールは変えない。ダークモードの切替状態〔`html.dark`、localStorage の `fundanalyzer.dark-mode`〕は仕組みを変えず、挙動が維持されることを検証する）
- データ層: 該当なし（スキーマ・既存データ・マイグレーションに触れない）
- インフラ影響: 該当は I（ビルド・リリース）と J（依存・互換）の 2 カテゴリ。それ以外は該当なし（詳細は 3.6）

## 関連
- 着手日: 2026-11-29 / 完了日: - / 担当: AI エージェント（計画）、実装は Claude サブエージェント
- ブランチ: `feature/tailwind4-defaults`（`develop` から派生し、`develop` へマージする）
- リリース: 他の修正と合わせて v2.6.1（pom は `2.6.1-SNAPSHOT`）。本番リリースは本タスクの対象外で、別途承認を得る
- 親タスク: [T20261127-modernize-stack](T20261127-modernize-stack.md)（段階 ⑧ で Tailwind 3 → 4 を「見た目を変えない」方針で移行し、互換設定を入れた。経緯は [stage8.md](T20261127-modernize-stack-attachments/stage8.md) と [stage8-baseline.md](T20261127-modernize-stack-attachments/stage8-baseline.md)）
- 事前計画ドキュメント: なし（本 md が一次情報源）。設計材料は互換設定の撤去に関する事前調査（作業用。要点を 3.1〜3.5 に転記）
- ADR: 新規の起票はしない（新規の依存・独自方式は導入しない。3.6 の J.1）。`docs/adr/ADR-002-stack-modernization.md` の「Tailwind 4 は互換設定で 3 系の見た目を保つ」の決定が変わるため、同 ADR に注記を追記する（3.6）

---

## Gate 1: 設計の承認

### レビュアー向けサマリ
- **判断してほしいこと**: 互換設定を段階ごとに外して Tailwind 4 の既定値へ移す設計、見た目が変わる箇所の事前了承（3.2）、合否基準（3.3 の D3）、検証方法（3.4）、テストの書き換えと基準画像の撮り直しを承認してよいか。あわせて、3.3 の決定事項 D1〜D5 を推奨つきの選択肢から選んでほしい。
- **重要な変更ポイント**:
  1. 外すのは `theme-v3.css` 全体（パレット 22 系統、角丸、影、行の高さ）と、`main.css` の互換スタイル（枠線の既定色、placeholder 色、`space-y-*` の選択子、3 層 box-shadow、rgb() 表記の 2 クラス、未使用の `--breakpoint-xs`）。外さず残すのは `@custom-variant dark`、`@plugin "@tailwindcss/forms"`、`@source`、`canvas` の `!important`、`[x-cloak]`。ボタンの cursor は承認者が決める（D2）。ライト時の入力欄のフォーカス枠線は、詳細度のハックをやめてクラス指定の正式な書き方へ直す（3.1）。
  2. ダークモードの `@custom-variant dark` は、Tailwind 公式の書き方と同一であることを調査で確認した。「正式な書き方へ直す」変更は発生せず、外さないことの確認と検証（切替が OS 設定に勝つこと）が作業の中身になる。
  3. 見た目の変化は、実測では次のとおり。彩度の高い色が最大 ΔE 3.6（OKLab ×100）動く、`text-[11px]` を含む行が約 3px 低くなる、`space-y-*` の該当 9 箇所で数 px のずれが出うる、ライトの入力欄のフォーカス時に枠線が青にならない（直さない場合）、クラス名を置換しない場合は `shadow-sm` が少し濃くなる。コントラスト比は 4.5:1 を新たに割る箇所がない（3.2）。
  4. 基準画像 20 枚は、パレットの 1〜3 段階の差で全枚が 0.1% を超えて失敗する見込みのため、全枚を撮り直す。旧基準は退避して新旧を画素比較し、色の差とレイアウトの差を分けて Gate 2 の資料に添付する。回帰テスト 3 本のうち、`MobileScreenshotRegressionTest` と `Phase8ScreenSnapshotTest` はコード変更なし、`ComputedStyleRegressionTest` は 6 件を不変条件と許容差つきの色比較へ書き換える（3.4）。
  5. 基準画像テストは先頭 1 画面しか撮らず、スクロール先・focus・展開状態を固定していない。手動確認項目と、必要最小限のテスト追加で補う（3.5、D5）。本番 Windows でのフォント描画は手元で確かめられない（3.7）。
- **確認してほしい観点**:
  1. D1（クラス名を 4 系へ置換するか）、D2（button の cursor）、D4（Chart.js のダーク時の目盛色）の推奨を採るか。
  2. D3 の合否基準が、色の見た目の変化を受け入れつつ、読めなくなる・操作できなくなることを防ぐ線として妥当か。
  3. 事前に了承する見た目の変化の一覧（3.2 の末尾）に、受け入れられないものがないか。

### 重点観点
- 影響範囲分析（参照層 / 状態層 / データ層）の網羅: 3.6
- 三本柱（テスト戦略 / セキュリティ方針 / ドキュメント計画）の確認・更新: 3.4、3.5、3.6
- スコープ確定（コア / 後回し / 対象外）: 3.8 の完了条件とスコープ外
- 依存追加判断: 追加なし（既存の `@tailwindcss/forms` と Tailwind 4 の機能のみ）。3.6 の J.1
- 完了条件（機能要件 / テスト要件 / ドキュメント要件 / スコープ外宣言）: 3.8
- 確認済みの事実（実測）と推測の区別: 本書では【確認】【公式】【推測】で表記する。確かめられなかった点は 3.9 に集約する
- 検証エージェントによる確認: Gate 1 依頼時点では未実施。実施した場合は更新履歴に追記する

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-29 |
| 回答日 | 2026-11-29 |
| **結論** | 合格 |
| **コメント** | 決定事項 D1〜D5 はすべて推奨案 |

---

## Gate 2: 最終確認

### レビュアー向けサマリ
- **判断してほしいこと**: 互換設定を外した後の画面を、前後比較の画像と合否基準の判定結果で見て、受け入れてよいか。
- **重要な変更ポイント**:
  1. 互換設定を設計の順序（S1〜S7）で外し、`theme-v3.css` を削除した。クラス名は 27 / 12 / 79 件を 4 系の名前へ置換した。ダークモード切替・cursor・フォーム部品の focus 枠線は機能として残し、focus はクラス指定へ移した。
  2. 基準画像 20 枚を撮り直した（撮り直し前の旧基準との比較は全 20 枚）。位置ずれのない 12 枚は色の変化だけ、8 枚は了承済みの V4・V5 による縦のずれ。
  3. `ComputedStyleRegressionTest` は不変条件と色差の比較へ書き換え、3 件を追加した（9 件）。
  4. 基準を超えた項目が 2 件ある: 画素の ΔE（紫文字の輪郭、最大 5.29）と、ダークの `-4.00%` のコントラスト低下 0.328（比は 5.1）。
  5. ドキュメント: ADR-002 に注記、`CLAUDE.md` に Tailwind 4 の方針を 1 行追記（3.6 で「実装時に判断」とした項目）、`main.css` のコメントを書き換えた。
- **確認してほしい観点**:
  1. 上記の 2 件を受け入れるか、色の指定を変えるか。
  2. corporate の desktop で下端が累計 +72px 伸びた点（V5 の機構どおり）を受け入れるか。
  3. 前後比較の画像（[comparison.html](T20261129-tailwind4-defaults-attachments/comparison.html)）と判定表（[judgement.md](T20261129-tailwind4-defaults-attachments/judgement.md)）に、了承していない変化がないか。

### 重点観点
- 差分レビュー（段階ごとのコミットと 3.4 の段階表の一致）
- 動作確認結果（前後比較の画像、合否基準の判定、手動確認項目の結果）
- 副次影響（見た目の変化の一覧との照合、コントラスト比、フォーカスの視認性）
- ドキュメント整合性（`CLAUDE.md` ほか 3.6 の更新対象）

### レビュアー記入欄
| 項目 | 内容 |
|---|---|
| 承認者 | iori-oiso |
| レビュー依頼日 | 2026-11-29 |
| 回答日 | 2026-11-29 |
| **結論** | **合格** |
| **コメント** | 合格。合否基準を超えた 2 件（色差 最大 5.29、コントラスト低下 0.328）と、銘柄詳細のデスクトップ表示の累計 72px の伸びを受け入れる |

---

<details>
<summary>AI 作業ログ（ステップ 1〜5 の詳細・通常時は折りたたみ）</summary>

### ステップ 1: 把握・整理

#### 1.1 承認者が決めた方針（変更しない）
- Tailwind 3 系の見た目を保つ互換設定（`src/main/frontend/styles/main.css` の互換スタイルと `styles/theme-v3.css`）を外し、Tailwind 4 の既定値へ全面的に移す。見た目の変化は受け入れる。
- 外すと機能が壊れるもの（class 方式のダークモード切替、ライト時の入力欄のフォーカス枠線）は外さず、Tailwind 4 の正式な書き方へ直す。
- 画面回帰の基準画像は撮り直す。3 系の値を固定している `ComputedStyleRegressionTest` は書き換える。
- ブランチは `feature/tailwind4-defaults`。リリースは他の修正と合わせて v2.6.1。

#### 1.2 調査の方法と記号
- 【確認】: 実ファイルの読み取り、または手元ビルドと headless Chromium の計算済みスタイルで実測した事実。
- 【公式】: Tailwind 公式ドキュメント（upgrade-guide、dark-mode）で確認した記述。
- 【推測】: 実測していない推論。
- 実測の方法: リポジトリは変更せず、`main.css` の写しを作業用の場所に置いて `@source` を絶対パスにし、tailwindcss CLI（4.3.5）でビルドした。
  - A = 互換設定あり（変更前）
  - D = 互換設定を全部外したもの（`@import "tailwindcss"`、forms、`@source`、dark の `@custom-variant`、breakpoint、canvas と `x-cloak` だけ残す）
  - E = D から dark の `@custom-variant` も外したもの
- 計算済みスタイルは、テンプレートの代表的なクラス列を持つ静的な確認用ページ（probe）を chrome-headless-shell で開いて取得した。アプリ（dev サーバ・SpringBootTest）は起動していない。したがって「実アプリ上の画面」で実測した値ではない。
- テンプレートと Java の view model のクラストークンは正規表現と HTML パーサで集計した。Thymeleaf の動的な式の評価結果までは追えていない。

#### 1.3 確認済みの事実
- Tailwind CSS / `@tailwindcss/cli` は 4.3.5、`@tailwindcss/forms` は 0.5.11。`tailwind.config.js` と `postcss.config.js` は存在せず、`@config` も使っていない。`@plugin` は forms の 1 件だけで、`@source inline()` による safelist 相当もない。【確認】
- `main.css` は 163 行、`theme-v3.css` は 266 行。互換設定の全体像は 3.1 の表にまとめた。【確認】
- テンプレートのクラス名は 3 系の名前のまま（`shadow-sm` 27 箇所、`shadow` 12 箇所〔`corporate-v2.html` のみ〕、`shadow-lg` 5、`shadow-xl` 2、`rounded` 79、`rounded-md` 28、`rounded-lg` 56、`rounded-xl` 21、`rounded-2xl` 10、`rounded-full` 27）。これは段階 ⑧ で公式ツールが行った改名（`rounded→rounded-sm`、`shadow-sm→shadow-xs`、`shadow→shadow-sm`）を、回帰テストのセレクタに合わせて戻した結果である。【確認】
- Chart.js の色は、JS（`app.js`）と `corporate-v2.html` に 3 系パレットの値を `rgb()` で直書きしており、CSS 変数とは連動していない。Chart.js はダークモードを知らず（`Chart.defaults` の設定がない）、軸・目盛・凡例の文字色は既定の `#666`。【確認】
- 画面回帰の構成: `MobileScreenshotRegressionTest`（5 画面 × desktop 1280x800 / mobile 390x844 × light / dark = 20 枚。基準は `src/test/resources/playwright-baselines/` の 20 枚）、`ComputedStyleRegressionTest`（6 件）、`Phase8ScreenSnapshotTest`。【確認】
- 画像比較は ARGB の完全一致で、差のある画素の割合が 0.1%（`MAX_DIFF_PIXEL_RATIO = 0.001`）を超えたら失敗する。画素ごとの色差ではなく、差のある画素の数だけを見る。撮るのは viewport の先頭 1 画面だけ（`captureBeyondViewport=false`）。撮影元は macOS の Chromium で、別 OS では一致しない。【確認】
- クラス名のセレクタを持つテストは `ComputedStyleRegressionTest` だけで、他のテスト（`src/test/java`）に `shadow-`・`rounded`・`space-y` の参照はない。`Phase8ScreenSnapshotTest` は `aside`・`header`・`main`・`table`・`[data-mobile-card]`・パネルの id だけを使う。【確認】
- テンプレート内のフォーム部品（`input`・`select`・`textarea`）は 33 個、`button` 要素は 69 個、`text-[11px]` は 4 箇所。【確認】
- 通常テスト（`-DexcludedGroups=playwright`）はこの CSS に依存しない。件数は T20261127 段階 ⑧ の記録で 1090 件。着手時に再測定して、このタスクの基準件数とする。【確認（段階 ⑧ の記録）】
- Playwright の 3 クラス（`-Dgroups=playwright`）は、段階 ⑧ の記録で 36 件（回帰 20、Phase 8 が 10、計算済みスタイル 6）がすべて成功し、全 20 枚の差分が 0.0000%。【確認（段階 ⑧ の記録）】

#### 1.4 関連コード・既存テスト
- `src/main/frontend/styles/main.css`、`styles/theme-v3.css`、`package.json`（`build:css` は `tailwindcss -i ./styles/main.css -o ../../../target/classes/static/css/app.css --minify`）
- `src/main/resources/templates/*-v2.html` と `fragments/*.html`（クラス名の置換対象）、`layout-v2.html`（Alpine の `:class="{ 'dark': dark }"` と localStorage `fundanalyzer.dark-mode`）
- `src/test/java/github/com/ioridazo/fundanalyzer/web/` の `MobileScreenshotRegressionTest`、`ComputedStyleRegressionTest`、`Phase8ScreenSnapshotTest`、`ScreenshotSupport`、`ManualMobileScreenshotTest`

### ステップ 2: プロトタイピング
画面の新規デザインはない。ただし、設計の根拠として、互換設定を段階的に外した CSS（A・D・E）を手元でビルドし、確認用ページで計算済みスタイルとコントラスト比を実測した。結果は 3.2 に載せた。実アプリでの実測は、実装後の検証（3.4）で行う。

### ステップ 3: 設計（影響設計＋テスト設計）

#### 3.1 互換設定の一覧

「扱い」の意味: **外す** = 設定を削除して Tailwind 4 の既定へ移す。**正式な書き方へ直す** = 機能を保ったまま、詳細度のハックなどをやめて公式の書き方にする。**残す** = 互換ではなく機能なので変更しない。**D〜** は 3.3 で承認者が決める。

| # | 場所 | 何を保っているか | 外すと何が変わるか | 扱い |
|---|---|---|---|---|
| C1 | `theme-v3.css` の色（22 系統 × 11 段） | 4 系の既定パレット（oklch）を 3 系の sRGB 値へ戻す。成果物で参照されるのは 96 色 | 彩度の高い色が最大 ΔE 3.6（purple-600）動く。slate 系は最大 0.8 で目に見えない。計算済みスタイルが `oklch(...)` 表記になる | 外す |
| C2 | `theme-v3.css` の `--color-black` / `--color-white` | 4 系の既定と同値 | 変化なし【確認】 | 外す |
| C3 | `theme-v3.css` の `--shadow-sm` / `--shadow`、`main.css` の `@layer utilities`（`.shadow` `.shadow-sm` `.shadow-lg` `.shadow-xl` の 3 層 box-shadow） | `shadow-sm` を 3 系の値にする。計算済み box-shadow の文字列を 3 層に固定する（テストの期待値のため） | クラス名を置換しない場合、`shadow-sm` が少し濃く広くなる。計算済み box-shadow は 5 層になる。bare `shadow`・`shadow-lg`・`shadow-xl` の見た目は変わらない【確認】 | 外す（D1 でクラス名を置換すれば見た目も変わらない） |
| C4 | `theme-v3.css` の `--radius` | `rounded`（bare）を 0.25rem にする | 変化なし。設定を外しても `.rounded { border-radius: 0.25rem }` が出力される【確認】 | 外す |
| C5 | `theme-v3.css` の `--radius-full` | `rounded-full` の計算値を `9999px` にする | 見た目は同じ。計算値が `9999px` から `3.35544e+07px` になる（テストの期待値に影響） | 外す |
| C6 | `theme-v3.css` の `--text-*--line-height`（xs・sm・base・lg・2xl の 5 つが使用中） | 子要素が font-size を変えたとき、継承される行の高さを固定長にする | `text-sm` の親の中の `text-[11px]` の行の高さが 20px から 15.71px になり、表の行が約 3px 低くなる【確認】 | 外す |
| C7 | `main.css` の `@theme { --breakpoint-xs: 375px; }` | 独自 breakpoint（3 系互換ではない） | `xs:` はテンプレートにも view model にも使用 0 件で、変化なし【確認】 | 外す（未使用の設定） |
| C8 | `main.css` の `@layer base` の `border-color: var(--color-gray-200, currentcolor)` | 色指定のない border / divide の既定色を 3 系の gray-200 にする（公式の例と同一【公式】） | 色指定のない枠線が文字色になる。静的に「幅だけ指定して色がない」要素は 11 箇所で、すべて `th:classappend` が色を付けるため、見た目の変化はほぼない【確認】。今後、色なしで `border` を書くと文字色の枠が出る（事故予防は失われる） | 外す |
| C9 | `main.css` の `button:not(:disabled), [role="button"]:not(:disabled) { cursor: pointer }` | 3 系の button の cursor（公式の例と同一【公式】） | button 69 個が `cursor: default` になる。`[role=button]` の `<a>` は変化なし【確認】 | D2 で決める（推奨: 残す） |
| C10 | `main.css` の `input::placeholder, textarea::placeholder { color: gray-400 }` | 3 系の placeholder 色 | 変化なし。`@tailwindcss/forms` が出す gray-500 が先に効いており、この規則は実質無効【確認】 | 外す |
| C11 | `main.css` の `.space-y-1/2/3/4/6` を `:not([hidden]) ~ :not([hidden])` の margin-top に戻す規則 | 3 系の `space-y` の選択子 | 子に `hidden` クラス（display:none）の要素があるコンテナで、余白の位置が数 px ずれる（3.2） | 外す（D1 の行 4 で、問題が出た箇所の扱いを決める） |
| C12 | `main.css` の `html:not(.dark) :is(input…, select, textarea):focus { border-color: blue-600 }` | ライトのフォーム部品の focus 時の枠線を青にする（forms の枠線色が `border-*` ユーティリティに負けないよう詳細度で上書き） | 外すと、ライトの入力欄・セレクトの focus 時の枠線が `border-slate-300` のままになり、forms の 1px の青いリングだけが識別手段になる【確認】 | 正式な書き方へ直す（3.1.1） |
| C13 | `main.css` の `.dark .dark\:border-amber-500\/40` と `.dark .dark\:bg-amber-500\/10` を rgb() 表記で出す規則 | 計算済みスタイルを `rgba(245, 158, 11, 0.4)` で比較するテストのため | 色の値は同じで、計算値が `oklab(...)` 表記になるだけ | 外す（テストの書き換えと同じ段階で） |
| C14 | `main.css` の `@custom-variant dark (&:where(.dark, .dark *))` | ダークモードを html の `.dark` で切り替える（`layout-v2.html` の Alpine が `.dark` を付け外しする） | 外すと `dark:` が `@media (prefers-color-scheme: dark)` に包まれて出力され、切替ボタンが効かなくなり OS 設定が勝つ【確認: E のビルド】 | 残す（3.1.2） |
| C15 | `main.css` の `@plugin "@tailwindcss/forms"` | フォーム部品の既定スタイル（互換ではなく機能） | 外すと input / select / textarea の枠・padding・focus リングが消える | 残す |
| C16 | `main.css` の `@source` 2 件 | v4 の自動検出は `frontend` 配下だけを見るため、templates と Java の view model を明示 | 外すとクラスが生成されない | 残す |
| C17 | `main.css` の `canvas { max-width/min-width/width !important }` と `[x-cloak] { display:none !important }` | Chart.js の inline サイズがモバイルではみ出すのを防ぐ。Alpine 起動前のちらつき防止 | 互換ではなく機能 | 残す |
| C18 | テンプレートのクラス名（`shadow-sm`・`shadow`・`rounded`）が 3 系の名前のままであること | 実質的に最大の互換要素。名前を 4 系へ置換すれば、値を 3 系に合わせる設定が不要になる | D1 の表のとおり | D1 で決める |
| C19 | Chart.js の色（JS に 3 系パレットの値を `rgb()` で直書き） | CSS 変数と連動しない | 本タスクでは変更しない。Tailwind の色との差は最大 ΔE 3.4 程度（3.2）。ダーク時の目盛色は D4 | 残す（D4 を参照） |

##### 3.1.1 ライト時の入力欄のフォーカス枠線（C12）を正式な書き方へ直す方針
- 現状の仕組み: forms が付ける focus スタイルの枠線色が、テンプレートの `border-slate-300` に負けるため、`main.css` に `html:not(.dark)` を使った詳細度の高い上書きを置いている。
- 直し方の方針: 上書き規則を削除し、フォーム部品（33 個）のクラスに、ライトの focus 時の枠線色（`focus:border-blue-600`）を明示する。ダークは、変更前と同じ見た目（枠線は `dark:border-slate-600` のまま、リングは blue-600）を保つために、`dark:focus:border-*` を明示するか、ダークの focus ではクラスが効かないことを計算済みスタイルで確認する。ユーティリティどうしの優先順位は variant の並びに依存するため、実装時にライト・ダークの両方で計算済みスタイルを実測して確定する（本書では確定しない）。
- 代案: `@layer base` に `:focus-visible` の共通規則を置く。ただし、ユーティリティはレイヤーで base より優先されるため、色指定のあるクラスには負ける。フォーム部品のクラスで明示する方針のほうが筋がよいと判断した【推測】。
- ダークの focus リング: blue-600 の対 slate-900 が 3.40、対 slate-800 が 2.79（非テキストの基準 3:1 を slate-800 背景では下回る）。3 系でも同じ（3.45 / 2.83）で、もともとの弱さである。書き直す箇所なので、ダークのリング色を明るい色にするかどうかを D3 の 3-c で決める。

##### 3.1.2 ダークモード切替（C14）は「直す」変更が発生しない
- 承認者の方針は「class 方式のダークモード切替を正式な書き方へ直す」だが、現状の `@custom-variant dark (&:where(.dark, .dark *))` は Tailwind 公式（dark-mode のドキュメント）の書き方と同一であることを確認した【公式】。コードの変更は発生しない見込みで、作業は次の 2 点になる。
  1. 互換設定を外した後も切替が効くこと（`html.dark` の付け外し、OS のライト・ダーク設定に関係なくボタンの状態が優先されること、localStorage の復元）を検証する。
  2. `main.css` のコメントは、互換ではなく機能であることが分かるように整える。
- 承認者の認識と食い違っている場合は、Gate 1 のコメントで指摘してほしい。

#### 3.2 変化の見込みと、影響する画面・要素

記号: 【確認】= 確認用ページと手元ビルドでの実測、【公式】= 公式ドキュメントとの照合、【推測】= 実測していない推論。ΔE は OKLab の差を 100 倍した値（自作の変換式で計算）。

| # | 変化 | 実測・根拠 | 影響する画面・要素 |
|---|---|---|---|
| V1 | パレットの色の差（C1） | 使用 96 色の ΔE は中央値 0.6、平均 1.0、最大 3.6【確認】。大きい順に purple-600 3.6、violet-600 3.4、indigo-600 3.2、fuchsia-400 3.1、rose-500 3.0、blue-600 3.0、pink-500 2.9、red-500 2.9、blue-500 1.9、amber-600 1.8。slate は 0.0〜0.8。blue-600 など一部は sRGB の範囲外で、sRGB に収めた値で計算している。Display P3 の画面ではやや鮮やかに見える【推測】 | slate 系は全面（本文・枠線・背景）で不可視差。見える側は blue-600（タブの選択状態・リンク・フォーカスリング）、rose と emerald（増減・良否の文字色とバッジ）、amber（「古い」バッジ・警告帯）、red-500・pink-500・purple・violet・indigo・fuchsia（指標カード・バッジ） |
| V2 | コントラスト比 | 同一要素の文字と背景、白・slate-50・slate-800・slate-900 面上の文字で、3 系 → 4 系の変化は最大 0.3、ほとんど 0.1 未満。4.5 をまたいだのは `text-rose-600` 白地 4.70 → 4.51（余裕 0.01）、`text-rose-600` slate-50 地 4.49 → 4.31（もともと 4.5 未満）、`dark:text-slate-400` on slate-700 4.04 → 3.94（もともと未満）【確認】。もともと低いものは変わらず低い: `text-slate-400` は白地 2.56 → 2.63（26 箇所）、`text-emerald-600` 3.77 → 3.67、`text-amber-600` 3.19、`text-amber-500` 2.15 | 「外すと新しく読めなくなる」ものは調査上なし。ただし rose-600 の白地は余裕 0.01 のため、実装後にブラウザの計算済み値で全組合せを測り直す（3.4） |
| V3 | 影（C3。D1 で置換しない場合のみ） | `shadow-sm` が 3 系の `0 1px 2px 0 rgb(0 0 0 / .05)` から 4 系の `0 1px 3px 0 rgb(0 0 0 / .1), 0 1px 2px -1px rgb(0 0 0 / .1)` になり、少し濃く広くなる【確認】。`shadow-xs`（4 系）は 3 系の `shadow-sm` と同値で、置換すれば変わらない【公式】 | `shadow-sm` 27 箇所: `analysis-v2`（5）、`analysis-distribution`（5）、`analysis-backtest`（7）、`dashboard-kpi`（4）、`analysis-chart`（2）、`index-v2`・`dashboard-v2`・`edinet-list-table`・`index-table`（各 1）のカードとパネル |
| V4 | 行の高さ（C6） | `text-sm` の親の中の `text-[11px]` の span が 20px から 15.71px【確認】。T20261127 段階 ⑧ の実測では表の行が 3px 低くなった | `text-[11px]` の 4 箇所: `index-v2` の一覧のバッジ行（2 箇所）、`analysis-v2` のランキングの「古い」バッジ（2 箇所）。`leading-*` は `leading-relaxed` 1 件のみ |
| V5 | `space-y-*` の余白の位置（C11） | 子に `hidden` の要素があるとき、先頭が hidden なら 3 系は最初の可視要素の上に余白が付き 4 系は付かない。末尾が hidden なら 3 系は最後の可視要素の下に余白がなく 4 系は付く（コンテナの下端が余白分だけ伸びる）。中間はどちらも隙間 1 つで同じ【確認: 確認用ページ】。段階 ⑧ の実測では、互換を入れる前の 4 系で corporate-mobile が 31%、edinet-list-detail-mobile が 2.4% の差分になった。余白は 4・8・12・16・24px の単位でずれる程度。実際の画面のどこが何 px ずれるかは HTML 構造からの推論で未実測【推測】 | 子に `hidden` / `sm:hidden` / `hidden sm:block` を持つ `space-y` のコンテナ（着手時点の行番号）: `corporate-v2.html` 89・284・390・471 行（space-y-6）と 598 行（space-y-4）、`edinet-list-v2.html` 12 行（space-y-4、6 番目が `sm:hidden`）、`fragments/edinet-list-table.html` 5 行・`fragments/index-table.html` 5 行（ともに space-y-3）、`index-v2.html` 130 行（space-y-4、5 番目が `sm:hidden`）。`fragments/edinet-document-card.html` 23 行は子 1 つだけで差なし |
| V6 | ライトの入力欄・セレクトの focus 枠線（C12） | 3.1.1 の直し方を採れば、変更前と同じ（枠線 blue-600 ＋ 1px リング blue-600）に保てる。直さずに外すと、枠線は slate-300 のままリングだけになる【確認】。リングの対白コントラストは 5.26 | フォーム部品 33 個（`index-v2` 5、`corporate-v2` 4、`edinet-list-v2` 2、`edinet-list-detail-v2` 2、`fragments/edinet-document-card` 14、`fragments/index-filter-setting` 5、`fragments/index-table` 1）。画像テストの対象外 |
| V7 | button の cursor（C9。D2 で外す場合のみ） | `pointer` から `default` へ【確認】。画像比較には写らない | button 69 個（サイドバー・ヘッダーのトグル、タブ、フィルター、折りたたみ、並び替え、お気に入り、ページ先頭へ戻る） |
| V8 | 枠線の既定色（C8） | 色なしの border が出る静的な箇所は 11 箇所（`border-b-2` のタブ 10 箇所は `th:classappend` が選択時 `border-blue-600`、非選択時 `border-transparent` を必ず付ける。`analysis-backtest.html` のホライズン選択ボタン 1 箇所も同様）。`divide-y` の 13 箇所はすべて `divide-slate-200 dark:divide-slate-700` 付き【確認】。Thymeleaf の動的クラスに色なしのものがないとは断言できない【推測】 | 見た目の変化はほぼなし |
| V9 | 画像比較への影響 | 比較は 1 画素でも ARGB が違えば差分に数える。slate-300 が 1 段階違うだけで枠線・文字の縁の画素が差分になるため、20 枚すべてが 0.1% を大きく超える見込み。超過の実測値は未取得【確認（コード読み）／未実測】 | 基準画像 20 枚 |
| V10 | 計算済みスタイルの表記 | 色が `oklch(...)`、半透明色が `oklab(...)`、`rounded-full` が `3.35544e+07px`、box-shadow が 5 層になる | `ComputedStyleRegressionTest` の期待値（3.4） |
| V11 | フォント | 互換設定はフォントを触っておらず、`font-sans` / `font-mono` の変数は A と D で同一【確認】。`font-mono` は 160 箇所。ただし macOS の Chromium での確認だけで、Windows のシステムフォント解決とレンダリングは未確認 | 全面（3.7 に明記） |

**このタスクとは無関係で、互換設定の有無にかかわらず適用される 4 系の変化**（外す対象ではないので変更しない）: `hover:` が `@media (hover: hover)` の中に入る（タッチ端末で hover の見た目が出ない）、`outline-none` → `outline-hidden`（forced-colors のみ差）、半透明色が `color-mix(in oklab, …)` で出力され計算値が `oklab()` 表記になる。

**Chart.js との整合**: Chart.js の色は 3 系の sRGB 値の直書きのまま変わらない。Tailwind 側の色（oklch）との差は blue-600 で ΔE 3.0、violet-600 で 3.4 程度。同系色が並ぶ凡例やバッジに、わずかな色ずれが見える可能性がある【推測】。

**事前に了承してもらう見た目の変化（まとめ）**
1. 彩度の高い色の微変化（最大 ΔE 3.6）。slate 系は不可視。
2. `text-[11px]` を含む行（index の一覧、analysis のランキング）が約 3px 低くなる。
3. `space-y-*` の該当 9 箇所で、数 px の余白のずれ。コンテナ下端の伸びによる下のカードとの間隔の変化。
4. D1 で `shadow-sm` を置換しない場合のみ: 影が少し濃く広くなる（27 箇所）。
5. D2 で cursor を残さない場合のみ: button の cursor が矢印のままになる。
6. 3.1.1 の直し方を採らない場合のみ: ライトの入力欄の focus で枠線が青にならない（リングのみ）。
7. Chart.js の色と Tailwind の色の、最大 ΔE 3.4 程度のずれ。

#### 3.3 承認者に決めてもらう事項（推奨つき）

D1〜D5 の回答を Gate 1 の記入欄のコメントに書いてほしい。回答がない項目は、推奨を採るのではなく、確認のために止まる。

##### D1. クラス名を 4 系の名前へ置換して見た目を保つか、3 系の名前のまま値の変化を受け入れるか（項目ごとに選択）

置換は機械的に行う（公式ツール `npx @tailwindcss/upgrade` の再実行が使えるかは未確認。使えない場合は置換スクリプト）。置換する場合は、`ComputedStyleRegressionTest` のクラス名セレクタ（`section.rounded-2xl.shadow-sm`、`button.w-full.rounded.border-slate-300`、`button.rounded-full.shadow-lg`、`section.overflow-hidden.rounded-xl.shadow-sm`）も同じ段階で書き換える。

| 項目 | 箇所数 | A: 4 系の名前へ置換 | B: 3 系の名前のまま | 推奨 |
|---|---|---|---|---|
| 1. `shadow-sm` | 27 | `shadow-xs` へ。値は 3 系の `shadow-sm` と同じで見た目は変わらない。`--shadow-sm` の定義と 3 層 box-shadow の規則（C3）が不要になる | 4 系の `shadow-sm` の値になり、影が少し濃く広くなる（V3）。置換の手間はない | **A** |
| 2. `shadow`（bare） | 12（`corporate-v2` のみ） | `shadow-sm` へ。4 系の `shadow-sm` は 3 系の `shadow` と同値で、見た目は変わらない。行 1 を A にする場合は、行 1 を先に置換してから行 2 を置換する（逆順だと `shadow-sm` が二重に置換される） | bare のまま。4 系でも `.shadow` は出力され同値で、見た目は変わらない【確認】。公式の改名表に載っており、将来のバージョンで削除される可能性がある【推測】 | **A** |
| 3. `rounded`（bare） | 79 | `rounded-sm` へ。値は同じで見た目は変わらない。変更はクラス名の機械置換と、テストのセレクタの書き換え | bare のまま。4 系でも `.rounded` は 0.25rem で出力され、見た目は変わらない【確認】。将来の削除の可能性は行 2 と同じ【推測】 | **A**（B でも見た目・機能に差はなく、将来の削除リスクと変更量だけが違う） |
| 4. `space-y-*`（子に `hidden` を持つコンテナ） | 9 | 該当コンテナを `flex flex-col gap-*` へ置換する。`gap` は display:none の要素を数えないので、hidden の有無に依存しなくなる。ただし 3 系・4 系のどちらとも完全には一致しない（先頭が hidden の場合、3 系は最初の可視要素の上に余白が付くが `gap` は付かない）。テンプレート改修になる | `space-y-*` のまま 4 系の挙動を受け入れる（V5）。数 px のずれ | **B を原則とし、検証で許容を超えた箇所だけ A**（許容の線は D3 の 3-b） |

名前を変えない項目（選択なし）: `rounded-full`（27。名前は同じで、計算値の表記だけ変わる）、`shadow-lg`（5）・`shadow-xl`（2）（値は同一）、`rounded-md`・`rounded-lg`・`rounded-xl`・`rounded-2xl`（値は同一）。`backdrop-blur-sm` と `outline-hidden` は段階 ⑧ で公式ツールが置換した名前で、変化なし。

##### D2. button の cursor が `pointer` から `default` になる点を受け入れるか、`pointer` を保つ指定を残すか

| 選択肢 | 内容 | 影響 |
|---|---|---|
| A: 受け入れる（互換規則を削除） | Tailwind 4 の既定（`cursor: default`）に従う。公式の方針とも一致する | button 69 個がホバーしても矢印のまま。クリックできる合図が減る。画像比較には写らないため、見落としやすい。`buttonsHavePointerCursor` は `default` の断言へ書き換える |
| B: 保つ（公式の書き方を残す） | `@layer base` の `button:not(:disabled), [role="button"]:not(:disabled) { cursor: pointer }` を残し、コメントを「互換」から「方針」へ書き換える。公式のアップグレードガイドが示す書き方と同一【公式】 | 見た目の変化なし。4 行の設定が残る。`buttonsHavePointerCursor` は変更なし |

**推奨: B**。クリックできることを示す操作上の合図であり、4 行の設定で保てるため。機能が壊れる類のものではないので、最終判断は承認者に委ねる。

##### D3. 合否基準（Gate 2 で判定する）

| # | 基準 | 内容 | 推奨 |
|---|---|---|---|
| 3-a | 対象 | 5 画面（index、analysis、edinet-list、edinet-list-detail、corporate）× light / dark × desktop 1280x800 / mobile 390x844 = 20 組を必須とする。これに加え、基準画像が撮っていない状態（analysis の backtest・distribution タブ、index の mobile アクションシート〔fixed bottom、`shadow-xl`〕、corporate の折りたたみ展開後、用語解説ポップオーバー、システムイベントの展開、各画面の先頭以外のスクロール位置）も対象にするか。補い方は D5 | 20 組 ＋ 追加状態 |
| 3-b | 画像の合否 | 撮り直し前の新旧比較（一時スクリプト。判定は画素の色差と要素の位置・寸法の差を分けて行う）: 色の差は ΔE ≤ 5（V1 の最大 3.6 に余裕を持たせた案）。位置・寸法の差は、事前に了承した変化（V4・V5）に由来するものに限り許容し、それ以外は 2px 以内。全 20 枚と追加状態の差分画像を目視して、了承していない変化がない。撮り直し後の新基準は、従来どおり 0.1% で比較し繰り返し撮影で 0.0000% を保つ。判定の構成要素: (a) 色差の上限（ΔE ≤ 5）、(b) 位置・寸法の差の上限（了承した変化以外は 2px 以内）、(c) 差分画像の目視。単独の採用（例: 目視のみ）も選べる | (a)・(b)・(c) をすべて満たすこと |
| 3-c | コントラスト比 | 本文・見出し・ラベル・バッジの文字: WCAG 2.1 の比を変更前から 0.3 を超えて下げず、4.5:1 を新たに割る箇所がない（V2 のとおり、調査上は該当なし）。ブラウザの計算済みの色から全組合せを測り直す。測り直して 4.5 を割った場合は、止まって承認者に相談する（候補: 該当クラスを 1 段濃い色へ変える／受け入れる）。非テキスト（フォーカスリング・枠線）は 3:1 を新たに割らない | 左のとおり |
| 3-c' | ダークのフォーカスリング | もともと blue-600 の対 slate-800 が 2.79 で 3:1 未満（3 系でも同じ）。選択肢: A: 変更前と同じ blue-600 のまま（悪化なし）、B: 書き直す箇所なので、ダークだけ明るい色（blue-400 など。3:1 を満たすかは未測定で、実装時に測って決める）へ変える | **B**（3.1.1 で書き直す箇所のため追加の手間が小さい。見た目の変化が 1 つ増える） |
| 3-d | フォーカスの視認性 | input / select / button / タブ / リンクを Tab で移動し、すべてでフォーカスが視認できる（light・dark 両方）。ライトの input の focus は、3.1.1 のとおり枠線の青とリングで識別できる | 左のとおり |
| 3-e | ダークモード切替 | 切替ボタンで `html.dark` が付与・解除され、OS のライト・ダーク設定のどちらでもボタンの状態が優先される。再読み込みで localStorage の値が復元される | 左のとおり |
| 3-f | 操作性 | cursor は D2 の回答に従う（無効の button は `pointer` でない）。htmx の部分更新（一覧のソート・ページング、タブ）、Alpine（折りたたみ・メニュー）、Chart.js（描画・リサイズ・mobile ではみ出さない）、lucide アイコン、Litepicker が動く。コンソールエラーと CSP 違反は変更前と同じで、CSP 違反は 0 件 | 左のとおり |
| 3-g | 見た目の変化の範囲 | 3.2 の「事前に了承してもらう見た目の変化」の範囲内であること。それ以外の変化が見つかった場合は、止まって相談する | 左のとおり |
| 3-h | テスト変更の承認 | 基準画像 20 枚の撮り直し、`ComputedStyleRegressionTest` の書き換え（3 系の rgb 値の完全一致から、不変条件と許容差つきの色比較へ。3.4）を承認する。`MobileScreenshotRegressionTest` に画素ごとの許容差を追加するかどうかも選択: A: 追加しない（新旧比較は一時スクリプトで行い、リポジトリに残さない）、B: 追加する | **A**（判定ルールの変更は撮り直し後の運用に影響するため、必要になった時点で別タスクで検討する） |

##### D4. Chart.js の目盛色がダーク時にコントラスト不足である点（もともとの問題）を、このタスクで直すか、スコープ外にするか

- 事実【確認】: Chart.js はダークモードを知らず、軸・目盛・凡例の文字色が既定の `#666`。slate-800 の上でコントラスト比 2.55、白の上では 5.74。互換設定とは無関係の既存の弱点で、互換設定を外しても悪化しない。
- 選択肢:
  - A: スコープ外にする。記録して後続タスクとする。3-c のコントラスト基準は DOM のテキストが対象で、`canvas` の中は含めない。
  - B: このタスクで直す。ダーク状態で `Chart.defaults` の文字色を明るい色へ切り替え、ダーク切替時にチャートを更新する。色を CSS 変数（`getComputedStyle(document.documentElement).getPropertyValue('--color-blue-600')` など）から読めば、Tailwind の色との ΔE 3.0〜3.4 のずれも解消できる。JS の変更、切替時の再描画、テストの追加が要る。
- **推奨: A**。互換設定の撤去とは原因も変更箇所も別で、JS の変更とチャート再描画の検証が加わると Gate 2 の判定が混ざるため。B を選ぶ場合は、段階を 1 つ追加する（3.4）。

##### D5. 基準画像テストの対象外の状態（スクロール先・focus・展開状態）の補い方

事実【確認】: 基準画像は viewport の先頭 1 画面だけを撮り、スクロール先、focus・hover、展開・タブ切替、htmx の部分更新後の状態は固定していない。`space-y` の差が出る箇所の多くは下の方にあり、画像テストは見ない。

| 選択肢 | 内容 | 効果と負担 |
|---|---|---|
| A: 手動確認のみ | 3.5 の手動確認項目を、実装後と Gate 2 の前に実施し、結果を前後比較の画像で添付する | 負担が最小。再発防止にならない |
| B: 手動確認 ＋ 不変条件のテスト追加 | A に加え、`ComputedStyleRegressionTest` に focus 時の計算済みスタイル（ライトの入力欄で枠線が青、リングあり。ダークで変更前と同じ）と、ダーク切替が OS のライト設定でも効くことの断言を追加する | 画像で見えない focus と切替を、以後も機械で守れる。テスト 2 件程度の追加 |
| C: 基準画像を拡張 | 全ページ撮影（`captureBeyondViewport`）と状態の固定（展開・タブ・focus）を基準画像のテストに加える | 守る範囲は最大。基準画像が増え、撮影の揺れ対策（高さの差、遅延表示）と保守の負担が大きい。別タスク向き |

**推奨: B**。

#### 3.4 検証方法

##### 3.4.1 互換設定を外す順序（1 段階 = 1 コミット）
色以外の変化（行の高さ・角丸と影・余白・フォーカス）を先に確定し、全画面に及ぶパレットの変更を最後に回す。変化の要因が 1 つの段階にだけ帰属し、画像の差分が何によるものか切り分けられる。ブランチは `feature/tailwind4-defaults`、コミットは段階ごとに 1 つ（コミットは実装担当が行う）。

| 段階 | 外す・直すもの | 期待される変化 | 特に見るもの |
|---|---|---|---|
| S0 | コード変更なし。着手時の基準測定と、比較用の「前」の資料の作成 | なし | 通常テストの件数、Playwright 36 件の成功、旧基準 20 枚と旧 `app.css` の退避、「前」の画像一式（3.4.2） |
| S1 | 死に設定: C2（`--color-black/white`）、C7（`--breakpoint-xs`）、C10（placeholder） | 見た目の変化なし | 画像差分 0（基準は変えない） |
| S2 | 行の高さ: C6 | `text-[11px]` を含む行が約 3px 低くなる（V4） | index の一覧のバッジ行、analysis のランキング |
| S3 | 角丸・影: C3・C4・C5 と、D1 で選んだクラス名の置換 | D1 で置換（A）なら見た目の変化なし。置換しない（B）項目は `shadow-sm` が濃くなる。`rounded-full` の計算値と box-shadow の文字列は変わる（テストの期待値の失敗は想定どおり） | analysis の各パネル、dashboard の KPI、corporate のカード |
| S4 | `space-y` 互換: C11（D1 の行 4 で選んだ置換を含む） | 該当 9 箇所で数 px のずれ（V5） | corporate-mobile、edinet-list-detail-mobile、index・edinet-list の一覧（スクロール先を含む） |
| S5 | フォーカス: C12 を 3.1.1 の方針で正式な書き方へ。3-c' で B を選んだ場合はダークのリング色も | ライトの入力欄の focus は変更前と同じ。ダークはリング色のみ変わる（B の場合） | 入力欄・セレクトの focus（ライト・ダーク。画像テストの対象外なので手動と計算済みスタイル） |
| S6 | 枠線の既定色: C8。cursor: C9（D2 の回答に従う。B なら規則を残してコメントだけ書き換え） | 見た目の変化なし（V8）。D2 で A の場合のみ cursor が `default` | 色なし border の有無（テンプレート全体の再点検）、cursor |
| S7 | パレット: C1（`theme-v3.css` の削除と `main.css` の `@import` の除去） | slate は不可視、彩度の高い色が最大 ΔE 3.6。Playwright の画像は全 20 枚が失敗する見込み | 色の目視（blue・rose・emerald・amber・purple）、コントラスト比、Chart.js の凡例との整合。0.1% 超過の実測値を記録（V9 の未実測を解消） |
| S8 | テスト都合の互換: C13 の削除と、`ComputedStyleRegressionTest` の書き換え（3.4.4）。D5 で B を選んだ場合の追加テスト | テストのみ | Playwright の計算済みスタイル 6 件（＋追加分）が成功 |
| S9 | 基準画像 20 枚の撮り直し（3.4.3）、新旧比較、目視、合否判定（D3） | 基準更新 | 全 20 枚と追加状態の目視、3.4.5 の Gate 2 資料 |
| （D4 で B を選んだ場合のみ） | Chart.js の目盛色のダーク対応 | ダーク時のチャートの文字が明るくなる | ダーク切替時のチャートの更新、コンソールエラー |

**各段階で共通して行うこと**
1. ビルド: `cd src/main/frontend && npm run build:css`、続いて `./mvnw -B package -DskipTests`（Java 25 の `JAVA_HOME` を指定する。手順は [stage8-baseline.md](T20261127-modernize-stack-attachments/stage8-baseline.md) の撮り直し手順に同じ）。
2. 通常テスト: `./mvnw -B test -DexcludedGroups=playwright` が全件成功し、件数が基準件数（S0 の測定値）を下回らない。これは各コミットの必須条件。
3. Playwright: `./mvnw -B test -Dgroups=playwright -DexcludedGroups=` を実行し、3 クラスの失敗内訳を記録する。S3〜S7 の途中では、3 系の値を固定している期待値が落ちるのは想定内だが、各段階の「期待される変化」に当てはまらない失敗が出たら、止まって原因を調べる。
4. 差分画像（`target/playwright-snapshots/diff-*.png`）を目視し、計算済みスタイルの変化表を更新する。
5. `app.css` のサイズを記録する（変更前は 55,371 B〔段階 ⑧ の記録〕）。
6. 各段階の記録は `T20261129-tailwind4-defaults-attachments/` 配下に段階ごとのファイルで残す。

**止まって相談する条件**: 期待される変化に当てはまらない画像・計算済みスタイルの差、3-c で 4.5:1 を割る組合せ、3-e のダーク切替が効かなくなる変化、コンソールエラー・CSP 違反の増加、ビルドや通常テストの失敗が原因不明のまま 2 回続くとき。

##### 3.4.2 前後比較の画像を Gate 2 の資料として添付する
- 「前」: S0 で、互換設定ありのビルド（変更前の `HEAD`）から、次の一式を撮る。「後」: S9 の完了時に、同じ条件で撮る。条件（viewport、テーマ、日付・バージョンなど揺れる表示の固定、animation の停止）は `ScreenshotSupport.freezeVolatileContent` に合わせる。
  - 基準画像と同じ 20 組（先頭 1 画面）
  - 追加状態: スクロール先（各画面の最下部まで。`captureBeyondViewport` を使う全ページ撮影）、analysis の backtest・distribution タブ、index の mobile アクションシート、corporate の折りたたみ展開後、用語解説ポップオーバー、システムイベントの展開、フォーム部品の focus（ライト・ダーク）
- 撮影は、リポジトリに残さない一時スクリプト、または `ManualMobileScreenshotTest`（起動済みの dev サーバを撮る確認用）で行う。どちらにするかは実装時に決める。基準画像のコードや比較ロジックは変えない。
- 添付先: `T20261129-tailwind4-defaults-attachments/`。前・後・差分（赤で差のある画素）の画像、色差（ΔE）の分布、位置・寸法の差の一覧、コントラスト比の表、手動確認の結果、計算済みスタイルの変化表を置く。本文には要約と相対リンクだけを書く。
- 比較の判定は D3 の 3-b に従う。差分画素は 32px 四方の格子で数えて、色の差（小さな差の画素が広く分布）とレイアウトの差（塊と位置ずれ）を分ける（段階 ⑧ の新旧比較と同じ方式）。

##### 3.4.3 基準画像の撮り直しの手順（S9）
1. 旧基準 20 枚（`src/test/resources/playwright-baselines/`）と、変更前の `app.css` をリポジトリ外へ退避する。
2. S8 まで完了し、通常テストが全件成功していることを確認する。
3. 撮り直し: `JAVA_HOME` を Java 25 にして `./mvnw test -Dtest=MobileScreenshotRegressionTest -DupdateBaselines=true -DexcludedGroups=`。撮り直しの実行は、過去に自動の権限判定で拒否された前例があるため、Gate 1 の承認（3-h）を記録として示して実行する。
4. 撮り直し後、`./mvnw -B test -Dgroups=playwright -DexcludedGroups=` を 2 回実行し、36 件すべて成功、全 20 枚の差分比率が 0.0000% であること（揺れの余地がないこと）を確認する。
5. 退避した旧基準と新基準を、画素単位で比較する（3.4.2）。
6. 新基準の全 20 枚を目視する（空の画像、崩れ、ダーク・ライトの取り違えがない）。
7. 撮り直した 20 枚をコミットする（コミット前に、画像以外の差分が混ざっていないことを確認する）。

基準画像は、この Mac（macOS・Playwright の Chromium・システムフォント）で撮ったものであり、別の OS・フォントでは一致しない。

##### 3.4.4 回帰テスト 3 本それぞれの扱い

| テスト | 扱い | 内容 |
|---|---|---|
| `MobileScreenshotRegressionTest` | コード変更なし。基準 20 枚の差し替えのみ | 許容 0.1%（`MAX_DIFF_PIXEL_RATIO`）は維持する。S7 で全 20 枚が失敗する見込み（V9）の実測値を記録し、S9 で撮り直す。画素ごとの許容差は追加しない（D3 の 3-h で A の場合） |
| `ComputedStyleRegressionTest` | 6 件を書き換える（S8）。目的を「3 系の値の固定」から「機能・可読性・操作性の不変条件」へ変える | 下の表 |
| `Phase8ScreenSnapshotTest` | 基本的に変更なし | 見た目は固定せず、描画の成立（title、`aside`・`header`・`main` の存在、mobile で `[data-mobile-card]` が可視で table が不可視、desktop ではその逆）、ダークモード切替ボタンの存在、backtest・distribution の fragment の読み込みだけを見る。クラス名のセレクタを使っていない【確認】ので、D1 の置換の影響を受けない。各段階で実行して成功を確認する |

`ComputedStyleRegressionTest` の書き換え方針:

| テスト | 変更前の断言 | 書き換え後 |
|---|---|---|
| `buttonsHavePointerCursor` | index・edinet-list・analysis の無効でない全 button の cursor が `pointer` | D2 で B なら変更なし。A なら `default` の断言へ |
| `lightBaseColors` | body 背景 `rgb(248, 250, 252)`、文字 `rgb(15, 23, 42)`、トグルの border-top-color `rgb(229, 231, 235)`・幅 0px | body の背景と文字を rgb へ変換して許容差つきで比較（slate-50・slate-900 に近い）、かつ文字と背景のコントラスト比 ≥ 4.5。border-top-color の断言は、C8 を外すと前提（色なし border の既定色）が消えるため削除する |
| `darkBaseColors` | ダークの body・文字・border-top-color | 同様に、許容差つきの色比較とコントラスト比 ≥ 4.5。border-top-color は削除 |
| `darkModeToggleChangesBackground` | 切替で `html.dark` が付き、body・aside の背景色が切り替わる、localStorage が `true` / `false` | 切替の断言（`html.dark`、背景色が変わる〔ライトより暗くなる〕、localStorage）は維持。具体的な rgb 値は許容差つきの比較へ。D5 で B なら、OS のカラースキームがライトでもボタンの状態が優先される断言を追加 |
| `radiusShadowBorderLight` | `rounded-md` 6px、`rounded` 4px、`rounded-xl` 12px、`rounded-2xl` 16px、`rounded-full` 9999px、box-shadow の 3 層の文字列、border 色（slate-200・300・amber-200）、背景色 | 角丸の px 値は維持（値は 4 系でも同じ）。`rounded-full` は十分大きい値（`9999px` または `3.35544e+07px`）であること。box-shadow は文字列の完全一致をやめ、`none` でなく外側の影の層があること。色は許容差つきの比較。D1 で置換した場合はクラス名のセレクタも書き換える |
| `borderColorDark` | ダークの border・背景（slate-700・600・800）と amber の半透明 `rgba(245, 158, 11, 0.4)` / `0.1` | 色は許容差つきの比較（半透明は α を含めて比較） |

- 色比較の共通ヘルパー: ブラウザが返す `oklch(...)`・`oklab(...)` を sRGB の rgb（α つき）へ変換する小さなヘルパーを共通化する。実装方式は (a) Java で変換式を実装する、(b) ブラウザの canvas に 1 画素描いて読み取る、のいずれかで、(b) が使えるかは未検証。許容差は、V1 の最大 ΔE 3.6 を上限の目安として実装時に実測で決め、承認者へ報告する。
- 4 系の既定パレットの期待値は、公式の既定値から決める（3 系の値は使わない）。

##### 3.4.5 コントラスト比・フォーカス・ダーク切替の検証
- コントラスト比: ブラウザの計算済みの色から、テキストを持つ要素の（文字色、実効背景色）の組を全画面（light・dark）で集め、WCAG 2.1 の比を変更前後で比較する。調査時の計算値（V2）は自作の変換式による参考値で、基準の判定には実測値を使う。
- フォーカス: Tab 走査で全 interactive 要素の focus 時の計算済みスタイル（枠線・リング・outline）を、変更前後で比較する（段階 ⑧ の 1,384 件比較と同じ考え方。ただし実アプリ上での実測は調査では未実施）。
- ダーク切替: Playwright で OS のカラースキームを light・dark の両方にして、ボタンの切替が優先されることを確認する。

#### 3.5 基準画像テストが先頭 1 画面しか撮らない点と、その補い方

**事実**【確認】: `MobileScreenshotRegressionTest` は viewport の先頭 1 画面だけを撮る（`captureBeyondViewport=false`）。スクロール先、focus・hover、展開状態、タブ切替、htmx の部分更新後の状態は固定していない。`space-y` の差が出るコンテナの多くは先頭画面の外にあり、フォーム部品の focus も画像には写らない。したがって、「20 枚が通った」ことは、これらの状態が変わっていないことを示さない。

**補い方**（推奨は D5 の B: 手動確認 ＋ 不変条件のテスト追加）
1. 3.4.2 の追加状態の前後比較画像で、スクロール先と展開状態の変化を目視する。
2. 次の手動確認項目を、実装後と Gate 2 の前に、dev 起動で（light / dark × desktop / mobile）実施し、結果を添付する。
   - `/v3/index`: 会社一覧の 4 タブ、システムイベントの展開、検索・フィルター入力の focus、mobile のアクションシート、最下部までのスクロール（`index-v2` の `space-y` と `index-table`）、button の cursor。
   - `/v3/corporate?code=9001`: 折りたたみの展開、Chart.js の描画・リサイズ・mobile でのはみ出し、用語解説ポップオーバー、前後ナビ、`space-y` の 5 箇所のスクロール先。
   - `/v3/edinet-list` と `/v3/edinet-list-detail?submitDate=2026-03-25`: 入力欄の focus（`edinet-document-card` の 14 個を含む）、一覧の `space-y`（スクロール先）、Litepicker。
   - `/v3/analysis`: backtest・distribution タブ、ランキングの「古い」バッジ行（`text-[11px]`）、パネルの影。
   - 共通: サイドバーの開閉、ダークモード切替（OS がダーク・ライトのそれぞれ）、htmx の部分更新、Tab 走査、コンソールエラーと CSP 違反。
3. D5 で B を選ぶ場合、`ComputedStyleRegressionTest` に、focus 時の計算済みスタイルの不変条件（ライトの入力欄で枠線が青系かつリングあり、ダークは変更前と同じ）と、OS のカラースキームがライトでもダーク切替が効くことの断言を加える（S8）。
4. dev の seed の提出日（2026-03〜04）は、2027 年 1 月中旬以降、一覧の絞り込みから外れる（親タスクの記録）。手動確認は、絞り込みの設定値を大きくするか、その前に行う。

#### 3.6 影響範囲分析・インフラ影響・三本柱・設計ドキュメント更新

**参照層（該当）**: 変更属性はシンボル参照の変更（CSS のクラス名・カスタムプロパティ・計算済みスタイルの期待値）。
| 対象 | 範囲 | 検出方法 |
|---|---|---|
| クラス名の置換（D1 で A を選んだ項目） | `shadow-sm` 27、`shadow` 12、`rounded` 79。`shadow-`・`rounded`・`space-y` を含むテンプレートは 19 ファイル（`corporate-v2`、`layout-v2`、`error`、`index-v2`、`analysis-v2`、`dashboard-v2`、`edinet-list-v2`、`edinet-list-detail-v2` と、`fragments/` の `dashboard-kpi`・`tooltip`・`analysis-distribution`・`analysis-chart`・`analysis-backtest`・`corporate-favorite-button`・`corporate-star-button`・`edinet-document-card`・`edinet-list-table`・`index-table`・`index-filter-setting`・`alert`）。Java の view model と `app.js` には、これらのクラス名の記述はない【確認】 | grep、`npm run build:css` の成果物でのクラスの有無、Playwright |
| クラス名のセレクタを持つテスト | `ComputedStyleRegressionTest` の 4 つのセレクタだけ。他の `src/test/java` に参照なし【確認】 | grep |
| カスタムプロパティ・規則の削除（C1〜C13） | `main.css`、`theme-v3.css` の内部のみ。他ファイルからの `@import` は `main.css` の 1 件。`var(--color-*)` 等を直接参照する JS・テンプレートは調査では見つかっていない（Chart.js は rgb 直書き）。`style=` 属性内の変数参照の有無は着手時に grep で再確認する | grep、ビルドの成否 |
| 計算済みスタイルの期待値 | `ComputedStyleRegressionTest` の 6 件（3.4.4） | Playwright |
| 基準画像 | 20 枚（`MobileScreenshotRegressionTest`）。`ManualMobileScreenshotTest` は基準を書き換えない | Playwright、目視 |
| 動的に生成されるクラス | Thymeleaf の `th:classappend` の評価結果。色なしの border が出るものがないかは、式を追えていない【推測】 | S6 で、テンプレートの `th:classappend` を全件点検し、実描画で確認 |

**状態層（該当なし）**: ステータス値・遷移ルールの変更はない。ダークモードの切替状態（Alpine の `dark`、`html.dark`、localStorage `fundanalyzer.dark-mode`）は仕組みを変えず、3-e で挙動の維持を検証する。

**データ層（該当なし）**: スキーマ・既存データ・マイグレーションに触れない。係数や分析結果にも関係しない（CLAUDE.md の「係数を変更したら一括再計算」の対象外）。

**インフラ影響チェック（infra-impact-checklist.md、A〜J）**
| カテゴリ | 判定 | 内容 |
|---|---|---|
| A 処理時間・タイムアウト | 該当なし | CSS のみの変更で、処理時間・タイムアウトに関わらない |
| B 外部サービス連携 | 該当なし | 外部通信を追加・変更しない |
| C データストア・スキーマ移行 | 該当なし | 上のデータ層のとおり |
| D バッチ・非同期処理 | 該当なし | スケジューラ・非同期処理に触れない |
| E リソース | 該当なし | `app.css` はテーマ定義の削除で小さくなる見込み（変更前 55,371 B）。実装時に実測を記録する |
| F 可用性・障害許容 | 該当なし | 起動・停止の手順に変更なし |
| G セキュリティ・認証認可 | 該当なし | CSP・CSRF・セキュリティヘッダーに触れない。インラインのスタイルや外部ホストからの読み込みを足さない。3-f でコンソールの CSP 違反が 0 件であることを確認する |
| H 監視・ロギング・アラート | 該当なし | ログ・メトリクスに触れない |
| I デプロイ・リリース | 該当 | `./mvnw package` の frontend ビルド（`build:css`）の成果物 `app.css` が変わる。v2.6.1 として他の修正と合わせてリリースする。本番リリースの手順・承認は本タスクの対象外（3.7）。`pipeline.yml` と `start.bat` は変更しない |
| J 互換性・依存関係 | 該当 | 新規の依存は追加しない（J.1: 追加なし。既存の `tailwindcss` / `@tailwindcss/cli` 4.3.5 と `@tailwindcss/forms` を使う）。Tailwind 4 の既定値に移すため、3 系互換のための独自設定が減る。ブラウザの下限は段階 ⑧ で Tailwind 4 を採った時点から変わらない |

**三本柱の差分**
- テスト戦略: 採用 — 画像回帰（基準の撮り直しと新旧の画素比較）、計算済みスタイルの不変条件テスト、手動確認項目、前後比較の画像。不採用 — 基準画像の全ページ・状態撮影への拡張（D5 の C。保守の負担が大きく別タスク向き）、画素ごとの許容差のテストへの追加（D3 の 3-h で A の場合。新旧比較は一時スクリプトで代える）。
- セキュリティ方針: 変更なし。コミット前に、画像・添付に秘密情報（API キー等）が写っていないこと、新規依存がないことを確認する。
- ドキュメント計画: 下の「設計ドキュメント更新」。

**設計ドキュメント更新**
- 更新: `docs/adr/ADR-002-stack-modernization.md`（「Tailwind 4 は互換設定で 3 系の見た目を保つ」の決定を、既定値へ移すと変更したことを注記する。本文は決定当時の記録として残す。ADR-001 が ADR-002 への注記で版の変化を示している書き方に合わせる）、`CHANGELOG.md`（v2.6.1 の変更点として、Tailwind 4 の既定値へ移行し画面の色・影・余白がわずかに変わることを、リリース時に追記）、`src/main/frontend/styles/main.css` のコメント（互換の記述を、機能・方針の記述へ）。
- 更新を検討: `CLAUDE.md`（フロントエンドの記載に、「3 系の見た目を保つ互換設定は置かない」方針を 1 行足すかどうか。実装時に判断し、足した場合は Gate 2 で報告する）。
- 更新しない: `README.md`（Tailwind 4 の記載のまま）、`docs/notes/T20261127-*`（履歴）、`develop/document/*.drawio`（CSS の版や互換設定の記述がない）。
- 記述規約: 陳腐化する記載（時制表現・進捗・個別タスクへの言及）を書かない。

#### 3.7 ブランチ・リリース・本番での確認の限界
- ブランチ: `feature/tailwind4-defaults`。`develop` から派生し、`develop` へマージする（CLAUDE.md のブランチ規約）。`main` への直接 push はしない。
- リリース: 他の修正と合わせて v2.6.1。本タスクの対象は `develop` へのマージまでで、v2.6.1 のリリース作業と本番への配備は別途承認を得て行う。
- **本番 Windows でのフォント描画は、手元（macOS）では確かめられない**。互換設定はフォントを触っておらず、`font-sans` / `font-mono` の変数は変更前後で同一であることを確認した【確認】が、Windows のシステムフォント解決とレンダリングは未確認。基準画像も macOS の Chromium 専用で、Windows では一致しない。このため、Gate 2 の合否は macOS での画像・計算済みスタイルに基づき、Windows での見た目は、v2.6.1 のリリース後に本番で 5 画面（light / dark）を目視するスモーク確認の項目に入れて確かめる（実施は別途承認するリリース手順の中で行う）。
- 本番の Windows では、フォントの違いによる行の高さ・折り返しの差で、`text-[11px]` を含む行や `space-y` の余白の見え方が、手元と異なる可能性がある【推測】。

#### 3.8 テスト設計と完了条件

**テストケース（自然言語）**

既存テストで守れる範囲:
- 通常テスト（`-DexcludedGroups=playwright`）: この CSS に依存せず、各段階で全件成功を保つ。
- `Phase8ScreenSnapshotTest`: 描画の成立、ダーク切替ボタンの存在、backtest・distribution の fragment の読み込み。
- `MobileScreenshotRegressionTest`: 先頭 1 画面の見た目（撮り直し後の基準に対して）。

書き換える・新たに足すテスト（S8）:
- T-CS（`ComputedStyleRegressionTest` の書き換え。3.4.4 の表のとおり）
  1. 全 button の cursor が D2 の回答どおり（B なら `pointer`）。
  2. ライト・ダークの body の背景と文字が、4 系の既定パレットの値に許容差内で一致し、コントラスト比が 4.5 以上。
  3. ダーク切替で `html.dark` が付き、背景色がライトより暗くなり、localStorage が更新される。再押下で戻る。
  4. 角丸の px 値、`rounded-full` が十分大きい値、box-shadow に外側の影の層があること、border 色・背景色が許容差内。
  5. ダークの border・背景と、amber の半透明（α 0.4 / 0.1）が許容差内。
- T-FO（D5 で B を選んだ場合のみ追加）
  1. ライトの入力欄・セレクトで focus 時の枠線が青系で、リングがある。
  2. ダークの入力欄で focus 時のリング色が、D3 の 3-c' の回答どおり。
  3. OS のカラースキームがライトの状態でも、ダーク切替ボタンの状態が優先される。OS がダークの状態でも同様に、ボタンでライトへ戻せる。
- 検証用の一時スクリプト（リポジトリに残さない）: 新旧画像の色差（ΔE）と位置ずれの比較、全組合せのコントラスト比の測定、Tab 走査での focus 時の計算済みスタイルの前後比較。

**手動の画面確認項目**: 3.5 のとおり。

**完了条件**
- 機能要件:
  1. 3.1 の表で「外す」とした互換設定がすべて削除され、「残す」としたものは機能が維持されている。「正式な書き方へ直す」とした C12 が、3.1.1 の方針で実装されている。D1・D2・D4 の回答が反映されている。
  2. ダークモード切替が、OS のカラースキームに関係なくボタンの状態で動く（3-e）。
  3. 全画面で、htmx・Alpine・Chart.js・lucide・Litepicker が動き、コンソールエラー・CSP 違反が増えていない（3-f）。
  4. 基準画像 20 枚が撮り直され、新基準で 36 件すべて成功し、全 20 枚が 0.0000% を保つ。
- テスト要件:
  1. 各段階で通常テストが全件成功し、件数が基準件数（S0 の測定値）以上。`./mvnw -B package -DskipTests` が成功する。
  2. `ComputedStyleRegressionTest` が 3.4.4 の方針で書き換えられ、成功する。D5 で B なら T-FO も成功する。
  3. D3 の合否基準（3-a〜3-g）の判定結果が、前後比較の画像・コントラスト表・手動確認の結果とともに添付されている。
  4. Gate 2 の資料（3.4.2）が揃っている。
- ドキュメント要件: 3.6 の「更新」が反映されている（ADR-002 への注記、`CHANGELOG.md`〔リリース時〕、`main.css` のコメント）。
- **スコープ外**:
  - Chart.js のダーク時の目盛色・凡例色の改善、Chart.js の色の CSS 変数化（D4 で A の場合。後続タスク）。
  - 本番へのリリース作業と、本番 Windows での目視確認（v2.6.1 のリリース手順の中で別途承認を得て実施）。
  - 基準画像のテストの拡張（全ページ・状態の撮影。D5 の C）。画素ごとの許容差の追加（3-h で A の場合）。
  - テンプレートの構造変更（`space-y` から `gap` への置換は、D1 の行 4 で許容を超えた箇所だけ）、画面の新規機能・仕様変更、業務ロジックの変更。
  - Tailwind・`@tailwindcss/forms` などの版の更新、4 系の他の機能（`@theme` の拡張、`@utility` など）の新規導入。
  - 色なしの `border` を書いた場合の事故を防ぐ仕組み（C8 を外すと失われる）の代替の導入。
  - 色覚・コントラストの既存の弱点（`text-slate-400` 26 箇所、`text-amber-500`、`text-emerald-600` など、もともと 4.5:1 未満のもの）の改善。変更前から悪化させないことだけを条件とする。

#### 3.9 確かめられなかった点
- 互換設定を全部外した後の `MobileScreenshotRegressionTest` の 20 枚が、実際に何 % 差分になるか（未実測。SpringBootTest の起動が要る）。「全 20 枚が 0.1% を超える」は、ARGB の完全一致のコードと色値の差からの推論。S7 で実測する。
- `space-y` の該当箇所で、実際の画面のどこが何 px ずれるか（HTML 構造からの推論。実測は段階 ⑧ の 2 画面だけ）。
- Thymeleaf の動的クラス（式の評価結果）に、色なしの border が出るものがないか。
- 実アプリ上での focus・hover の計算済みスタイル（調査の確認用ページは代表クラス列の静的ページで、段階 ⑧ の 1,384 件の比較とは別物）。
- 3.1.1 の直し方（フォーム部品のクラス指定）で、ライト・ダークの優先順位が意図どおりになるか。ユーティリティどうしの優先順位は variant の並びに依存し、実装時に実測して確定する。
- Display P3 の画面での oklch の見え方（ΔE は sRGB に収めた値で計算）。
- Windows（本番機）でのフォント解決とレンダリング。基準画像は macOS 専用（3.7）。
- Tailwind 4 の bare `rounded`・bare `shadow` が将来のバージョンで削除されるか（4.3.5 では出力される。公式の改名表には載っている）。
- Litepicker の CSS が `main.css` に取り込まれていないため、その見た目が Tailwind の変更に影響されるか。`ManualMobileScreenshotTest` は実行していない。
- 公式ツール `npx @tailwindcss/upgrade` の再実行で、D1 の置換ができるか。
- 色比較ヘルパーの実装方式（Java で変換するか、ブラウザの canvas で読むか。後者は未検証）。
- ダークのフォーカスリングに blue-400 などを使った場合のコントラスト比（未測定）。
- 検証エージェントによる Gate 1 の確認（依頼時点では未実施）。

### ステップ 4: 実行サイクル
実装順序は 3.4.1 の S0〜S9 のとおり。各段階の記録（コミット、`app.css` のサイズ、Playwright の失敗内訳）は [stages.md](T20261129-tailwind4-defaults-attachments/stages.md)。

**実績**
- S0: 変更前の状態で通常テスト 1,094 件成功（基準件数）、Playwright 36 件成功、画像 20 枚すべて 0.0000%、`app.css` 55,371 B。旧基準 20 枚と `app.css` をリポジトリ外へ退避した。
- S1〜S7: 設計の順序どおり互換設定を外した。各段階の画像の失敗は想定どおり（S2 は analysis の 4 枚、S4 は edinet-list-detail-mobile・corporate-mobile の 4 枚が加わる。S3・S5・S6 は画素が変わらない。S7 で 20 枚すべて）。
- S3 のクラス名の置換件数は 27 / 12 / 79 で、見込みと一致した（19 ファイル）。置換は公式ツールの再実行ではなく、一回限りの機械置換で行った。
- S5 のフォーム部品は可視 14 個。設計書の「33 個」は `type="hidden"` の 19 個を含む数だった。
- S8: `ComputedStyleRegressionTest` を 6 件から 9 件にした（D5 の B。`darkModeToggleOverridesOsColorScheme`、`formControlFocusLight`、`formControlFocusDark` を追加）。色の許容差は OKLab ×100 の ΔE ≤ 2.0。
- S9: 基準画像 20 枚を撮り直した。撮り直し前に、旧基準との差を全 20 枚について計測した（[judgement.md](T20261129-tailwind4-defaults-attachments/judgement.md)）。

**設計との差**
- `app.css` は小さくならず、55,371 B → 55,956 B（+585 B）になった（E の見込みと逆。oklch の変数が 3 系の hex より長い）。
- 通常テストの基準件数は、設計書の記載（1,090）ではなく 1,094 件（変更前後で同数）。
- 新基準の再現性は、`index-desktop` が 2 回とも 0.0004%（4 画素）で、「全 20 枚が 0.0000%」にならなかった。許容 0.1% は大きく下回る。変更前の基準でも同じ画面が 1 回 0.0006% になった。
- corporate の desktop で、`space-y` の末尾の非表示の子により、下端が累計 +72px 伸びた（V5 の機構どおりだが「数 px」より大きい）。
- Litepicker はテンプレートから使われておらず（`app.js` が `window.Litepicker` に載せるだけ）、操作の確認をしていない。

**基準を超えた項目（承認者の判断を仰ぐ）**: ① 画素の ΔE（corporate-desktop の light 5.29、dark 5.09。紫文字の輪郭の 79 画素。要素の色差は最大 3.52）、② ダークの `-4.00%` のコントラスト比の低下 0.328（基準 0.3。比は 5.1）。詳細は [judgement.md](T20261129-tailwind4-defaults-attachments/judgement.md)。

### ステップ 5: 多軸検証
| 観点 | 結果 |
|---|---|
| コード品質 | `theme-v3.css` を削除し、`main.css` に残るのは機能（`@plugin`・`@source`・`@custom-variant dark`・cursor・`canvas`・`[x-cloak]`）だけ。コメントは互換の記述から方針の記述へ書き換えた |
| テスト構造品質 | 書き換えた断言は、3 系の rgb の完全一致から、機能・可読性・操作性の不変条件（色差、コントラスト比、cursor、角丸、外側の影、OS に勝つ切替、focus）へ。`@custom-variant dark` の削除で `darkModeToggleOverridesOsColorScheme` が失敗することを確かめた |
| 機能完全性 | 完了条件の機能要件 1〜4 を満たす（基準画像は撮り直し済み。新基準で 39 件成功を 2 回）。D1〜D5 は推奨案を反映した |
| セキュリティ | CSP・CSRF・セキュリティヘッダーに触れていない。インラインのスタイル・外部読み込みを足していない。新規依存なし。コンソールの CSP 違反は 0 件。画像・添付に秘密情報は写っていない（seed のテストデータのみ） |
| ドキュメント整合性 | ADR-002 に注記を追記、`CLAUDE.md` に 1 行追記、`main.css` のコメントを書き換えた。`CHANGELOG.md` はリリース時に追記する（本タスクの対象外） |

### コミット・検証履歴
検証環境: macOS（Darwin 25.6.0）、Java 25、Tailwind CSS 4.3.5、`@tailwindcss/forms` 0.5.11。

| 段階 | コミット |
|---|---|
| Gate 1 の記録 | `1b79798d` |
| S1 | `ac5ff818` |
| S2 | `a02ec8d7` |
| S3 | `1dbb0d26` |
| S4 | `0779bb47` |
| S5 | `91db8f3a` |
| S6 | `6be3bad4` |
| S7 | `42ddc89e` |
| S8 | `1754e289` |
| S9（基準画像） | `26e8b3df` |

- 通常テスト: `./mvnw -B clean test -DexcludedGroups=playwright` が 1,094 件成功（失敗 0）。変更前も 1,094 件。
- Playwright: `./mvnw -B test -Dgroups=playwright -DexcludedGroups=` を撮り直し後に 2 回実行し、2 回とも 39 件成功（回帰 20、Phase 8 が 10、計算済みスタイル 9）。
- 基準画像の撮り直し: `./mvnw test -Dtest=MobileScreenshotRegressionTest -DupdateBaselines=true -DexcludedGroups=`（20 件成功）。
- 前後比較の資料: [T20261129-tailwind4-defaults-attachments/](T20261129-tailwind4-defaults-attachments/)（[comparison.html](T20261129-tailwind4-defaults-attachments/comparison.html)、[judgement.md](T20261129-tailwind4-defaults-attachments/judgement.md)、[stages.md](T20261129-tailwind4-defaults-attachments/stages.md)）。

</details>

---

## 添付ファイル参照

`T20261129-tailwind4-defaults-attachments/` 配下に、段階ごとの記録、前後比較の画像（前・後・差分）、色差と位置ずれの一覧、コントラスト比の表、手動確認の結果、計算済みスタイルの変化表を置く。各 Gate セクションから相対リンクで参照する。

## 差し戻し対応履歴
なし

## 更新履歴
| 日付 | 概要 |
|---|---|
| 2026-11-29 | 初版（Gate 1 依頼）。互換設定の撤去に関する事前調査（実測は確認用ページと手元ビルドによる）に基づき、互換設定の一覧、変化の見込み、承認者に決めてもらう事項 D1〜D5、検証方法、完了条件を記載 |
| 2026-11-29 | Gate 1 合格（D1〜D5 はすべて推奨案）を記録。S0〜S9 を実装し、ステップ 4・5・コミット履歴、Gate 2 のサマリ、前後比較の資料（添付）を追記 |


</details>
