# 段階ごとの記録

設計書 3.4.1 の段階（S0〜S9）ごとに、変えたもの、コミット、`app.css` のサイズ、Playwright の結果を記録する。
Playwright は `MobileScreenshotRegressionTest`・`Phase8ScreenSnapshotTest`・`ComputedStyleRegressionTest` の 3 クラスを各段階で実行した。
画像の差分率は、旧基準（変更前）に対する値。「失敗」は許容 0.1% を超えたもの。

検証環境: macOS（Darwin 25.6.0）、Java 25、Tailwind CSS 4.3.5、`@tailwindcss/forms` 0.5.11。

## 一覧

| 段階 | コミット | 変えたもの | `app.css`（B） | 画像の失敗 | 計算済みスタイルの失敗 |
|---|---|---|---|---|---|
| S0 | なし | 着手時の測定（変更なし） | 55,371 | 0 / 20（全 20 枚 0.0000%） | 0 / 6 |
| S1 | `ac5ff818` | `--color-black/white`、`--breakpoint-xs`、placeholder 色の規則を削除 | 55,277 | 0 / 20（19 枚 0.0000%、`index-desktop` 0.0006%） | 0 / 6 |
| S2 | `a02ec8d7` | `--text-*--line-height` を削除（行の高さ） | 55,323 | 4 / 20（analysis） | 0 / 6 |
| S3 | `1dbb0d26` | クラス名の置換（`shadow-sm`→`shadow-xs` 27、`shadow`→`shadow-sm` 12、`rounded`→`rounded-sm` 79）、`--shadow-sm`・`--shadow`・`--radius`・`--radius-full`、3 層 box-shadow の規則を削除 | 55,166 | 4 / 20（S2 と同じ。置換による画素の変化なし） | 1 / 6（box-shadow が 5 層の文字列） |
| S4 | `0779bb47` | `space-y-*` の 3 系の選択子の規則を削除 | 54,521 | 8 / 20（analysis 4、edinet-list-detail-mobile 2、corporate-mobile 2） | 1 / 6 |
| S5 | `91db8f3a` | focus 枠線の詳細度の上書きを削除し、フォーム部品 14 個にクラスを指定 | 54,507 | 8 / 20（S4 と同じ。画素の変化なし） | 1 / 6 |
| S6 | `6be3bad4` | 枠線の既定色の規則を削除。cursor の規則はコメントを方針へ書き換えて残す（D2） | 54,335 | 8 / 20（S4 と同じ） | 3 / 6（色なし border を前提にした断言 2 件を含む） |
| S7 | `42ddc89e` | `theme-v3.css` を削除し `@import` を除去（パレット） | 56,070 | 20 / 20（light 1.78〜31.89%、dark 98.3〜99.5%） | 5 / 6 |
| S8 | `1754e289` | rgb() 出力の amber 2 規則を削除。`ComputedStyleRegressionTest` を書き換え、3 件を追加 | 55,956 | 20 / 20 | 0 / 9（9 件に増えた） |
| S9 | `26e8b3df` | 基準画像 20 枚の撮り直し | 55,956 | 0 / 20 | 0 / 9 |

`app.css` は、変更前 55,371 B、変更後 55,956 B（+585 B、+1.1%）。設計書の見込み（テーマ定義の削除で小さくなる）と逆で、3 系の hex の変数より oklch の変数のほうが長いため。

## 段階ごとの変化

### S1: 効果のない設定

CSS の差分は、placeholder の規則 1 つとテーマ変数だけ。画像は 19 枚が 0.0000%。`index-desktop` が 0.0006%（6 / 1,024,000 画素）になったが、S2 以降で再現しなかった。

### S2: 行の高さ

`text-[11px]` を含む行が低くなる。画像は analysis の 4 枚だけが変わる（desktop 1.3035%・1.3036%、mobile 4.2867%・3.7732%）。差分はランキングの行の縦ずれ。index は先頭画面にそのバッジ行が入らず、変わらない。

### S3: クラス名の置換

置換の件数は設計書の見込み（27 / 12 / 79）と一致した（19 ファイル）。値は 3 系と同じなので画素は変わらない。計算済みスタイルの失敗 1 件は、box-shadow の文字列が 3 層から 5 層になったことによる（想定どおり。S8 で書き換えた）。

### S4: `space-y`

段階 ⑧ の記録（corporate-mobile 31%、edinet-list-detail-mobile 2.4%）と同じ値になった。corporate-mobile は、先頭の非表示の子による 24px の余白がなくなって全体が詰まる。

### S5: focus 枠線

可視のフォーム部品は 14 個（設計書の「33 個」は `type="hidden"` の 19 個を含む数）。付けたクラスは `focus:border-blue-600 dark:focus:border-slate-600 dark:focus:ring-blue-400`。確認用ページの実測で、ライトは枠線 blue-600 とリング blue-600、ダークは枠線 slate-600 とリング blue-400 になることを確かめた。画像は変わらない（focus は画像に写らない）。

### S6: 枠線の既定色

テンプレートの `border` / `divide` を点検した。静的な class で幅だけ指定して色がないものは 11 箇所（`border-b-2` のタブ 10 と `rounded-full border` のボタン 1。設計書と一致）で、analysis の 3 つは Alpine の `:class`、残りは `th:classappend` が色を付ける。式の中に幅だけの記述はなく、Java の view model にもない。

### S7: パレット

画像は 20 枚すべてが許容を超えた。light は 1.78〜31.89%、dark は背景色が 1 段階違うだけで 98.3〜99.5%。ΔE は [judgement.md](judgement.md) の表のとおり。

### S8: テストの書き換え

`ComputedStyleRegressionTest` は 6 件から 9 件になった。新規 3 件は `darkModeToggleOverridesOsColorScheme`、`formControlFocusLight`、`formControlFocusDark`。`@custom-variant dark` を一時的に消すと `darkModeToggleOverridesOsColorScheme` が失敗することを確かめた（確認後に復元した）。

### S9: 基準画像の撮り直し

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home
./mvnw test -Dtest=MobileScreenshotRegressionTest -DupdateBaselines=true -DexcludedGroups=
```

20 件成功。全 20 枚を目視し、空の画像・崩れ・ライトとダークの取り違えがないことを確かめた。撮り直し後に `./mvnw -B test -Dgroups=playwright -DexcludedGroups=` を 2 回実行し、2 回とも 39 件成功（回帰 20、Phase 8 が 10、計算済みスタイル 9）。画像は 19 枚が 0.0000%、`index-desktop` が 0.0004%（4 / 1,024,000 画素）。

## 通常テスト

[judgement.md](judgement.md) とは別に、最終コミットでの結果を [../T20261129-tailwind4-defaults.md](../T20261129-tailwind4-defaults.md) の「コミット・検証履歴」に記録する。
