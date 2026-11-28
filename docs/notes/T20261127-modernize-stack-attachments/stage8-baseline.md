# 段階 ⑧ 着手前の基準画像と静止画で検知できない回帰のテスト

フロントエンド更新の前に、画面の回帰テストを「いまの見た目を基準に、更新後の差を検知できる状態」にした記録。
変更は `src/test` 配下のみ（main・テンプレート・frontend・seed・マイグレーションは未変更）。

## 変更点

| 項目 | 内容 |
|---|---|
| 基準画像の撮影元 | `MobileScreenshotRegressionTest`（SpringBootTest が起動したアプリ、H2 と seed）に一本化。`-DupdateBaselines=true` で基準を書き出す。`ManualMobileScreenshotTest` は起動済み dev サーバを `target/manual-screenshots/` に撮る確認用に限定し、基準の上書きをやめた |
| 対象 | 5 画面（index / analysis / edinet-list / edinet-list-detail / corporate）× desktop 1280x800・mobile 390x844 × light・dark = 20 枚 |
| ダークモード | localStorage `fundanalyzer.dark-mode` を読み込み前に書く（`layout-v2.html` の Alpine 状態と同じキー）。light 側も `false` を書き、`prefers-color-scheme` も合わせる |
| analysis のランキング | テスト側で `app.config.view.analysis.ranking-exclude-days=100000` を指定。seed の `valuation_view.target_date`（2026-04-30）が 90 日の除外で空になる問題を回避。`Phase8ScreenSnapshotTest` にも同じ指定（`screenshotEachScreen[4]` が通る） |
| 日付による劣化の予防 | `app.config.view.edinet-list.size` と `app.config.view.corporate.size` も同様に大きくし、seed の提出日（2026-03〜04）が一覧の絞り込み（400 日・300 日）から外れる 2027 年春以降も基準が成り立つようにした |
| 揺れの除去 | 撮影前にフッターのバージョンを `v0.0.0`、会社リスト更新日を `2000-01-01 00:00:00`、株価未更新日数を `(0日)` に差し替え、アニメーション・transition・キャレットを止める（`ScreenshotSupport.freezeVolatileContent`） |
| 削除 | 参照の無い `valuation-desktop.png`・`valuation-mobile.png` |
| 追加テスト | `ComputedStyleRegressionTest`（6 件、下記） |
| 許容値 | 2% から 0.1% へ。根拠: 同一環境・同一コードの繰り返し撮影で全 20 枚が 0.0000%（揺れの余地なし）。Tailwind 更新で起きる 1px 級の枠線・影・角丸の変化は画面全体に対し 0.01〜0.1% 程度であり、2% では見逃すため |

## 基準画像と差分比率（実測）

基準は撮り直し直後に撮ったもの。1 回目・2 回目は `-Dgroups=playwright` の全件実行、3 回目は許容値を 0.1% にした後の回帰テスト単体の実行。

| 画像 | テーマ | viewport | 1 回目 | 2 回目 | 3 回目 |
|---|---|---|---|---|---|
| index-desktop.png | light | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| index-desktop-dark.png | dark | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| index-mobile.png | light | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| index-mobile-dark.png | dark | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| analysis-desktop.png | light | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| analysis-desktop-dark.png | dark | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| analysis-mobile.png | light | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| analysis-mobile-dark.png | dark | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-desktop.png | light | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-desktop-dark.png | dark | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-mobile.png | light | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-mobile-dark.png | dark | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-detail-desktop.png | light | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-detail-desktop-dark.png | dark | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-detail-mobile.png | light | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| edinet-list-detail-mobile-dark.png | dark | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| corporate-desktop.png | light | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| corporate-desktop-dark.png | dark | 1280x800 | 0.0000% | 0.0000% | 0.0000% |
| corporate-mobile.png | light | 390x844 | 0.0000% | 0.0000% | 0.0000% |
| corporate-mobile-dark.png | dark | 390x844 | 0.0000% | 0.0000% | 0.0000% |

実行結果:

| 回 | コマンド | 結果 |
|---|---|---|
| 1 | `./mvnw -B test -Dgroups=playwright -DexcludedGroups=`（許容 2%） | 36 件成功（回帰 20、Phase 8 が 10、計算済みスタイル 6） |
| 2 | 同上 | 36 件成功 |
| 3 | `./mvnw -B test -Dtest=MobileScreenshotRegressionTest -DexcludedGroups=`（許容 0.1%） | 20 件成功 |

所要時間は回帰 20 件で約 140 秒、計算済みスタイル 6 件で約 80 秒。

## 計算済みスタイルのテスト（`ComputedStyleRegressionTest`）

実測値を固定する（Tailwind 3 の現行ビルド）。

| テスト | 固定する値 |
|---|---|
| ボタンの cursor | index / edinet-list / analysis の無効でない button がすべて `pointer` |
| ライトの基本色 | body 背景 `rgb(248, 250, 252)`、文字 `rgb(15, 23, 42)` |
| 色指定なし border の既定色 | ダークモード切替ボタンの border-top-color `rgb(229, 231, 235)`・幅 0px（light・dark とも） |
| ダークの基本色 | body 背景 `rgb(15, 23, 42)`、文字 `rgb(241, 245, 249)` |
| 切替 | ボタン押下で `html.dark` が付き body 背景が `rgb(15, 23, 42)`・aside が `rgb(30, 41, 59)` に変わり、localStorage が `true`。再押下で戻る |
| 角丸・影（light） | `rounded-md` 6px、`rounded` 4px、`rounded-xl` 12px、`rounded-2xl` 16px、`rounded-full` 9999px、`shadow-sm`・`shadow-lg` の box-shadow 文字列、border 色（slate-200・slate-300・amber-200） |
| border・半透明色（dark） | slate-700 `rgb(51, 65, 85)`、slate-600 `rgb(71, 85, 105)`、amber `rgba(245, 158, 11, 0.4)` / `0.1` |

## 基準画像の目視確認（Read で全 20 枚を開いた）

| 画像群 | 結果 |
|---|---|
| index（desktop・mobile、light・dark） | 崩れなし。システムイベント、タブ、検索、一覧が表示される。dark は背景・カード・バッジが暗色、light は明色で意図どおり。mobile は下部ナビ表示 |
| analysis | ランキングが表示される（B・D・A・C の 4 社）。mobile はカード表示で「古い」バッジ付き。警告帯（15 件・`(0日)`）、タブ、フッター `v0.0.0`（desktop）。dark・light とも意図どおり |
| edinet-list | ボタン 2 つ、更新日 `2000-01-01 00:00:00`、一覧が表示される。light・dark とも問題なし |
| edinet-list-detail | サマリ、書類詳細、入力欄が表示される。dark で入力欄・青系パネルが暗色。崩れなし |
| corporate | バリュエーションサマリー、Chart.js の折れ線、会社情報が表示される。dark でチャートの軸・グリッドが暗色。mobile は前後ナビが下部に表示 |

空の画像、崩れた画像、ダーク・ライトの取り違えは無かった。

## 撮り直し手順

基準画像は、この Mac（macOS・Playwright の Chromium・システムフォント）で撮ったものが以後の比較の基準になる。別の OS・フォントでは一致しない。

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home
./mvnw test -Dtest=MobileScreenshotRegressionTest -DupdateBaselines=true -DexcludedGroups=
```

撮り直したあとは `src/test/resources/playwright-baselines/` の画像を目視してから採用する。比較実行は `./mvnw test -Dgroups=playwright -DexcludedGroups=`。

## 通常テスト

結果は末尾に追記する。
`./mvnw -B clean test -DexcludedGroups=playwright`: 1090 件、失敗 0、BUILD SUCCESS。
