# Gate 2 判定表（合否基準 3-a〜3-h）

設計書 [T20261129-tailwind4-defaults.md](../T20261129-tailwind4-defaults.md) の 3.3 D3 の基準を、実測で 1 項目ずつ判定する。
前後比較の画像は [comparison.html](comparison.html)、段階ごとの記録は [stages.md](stages.md)。

判定の記号: 合格 = 基準を満たす。**基準超過（要判断）** = 基準の数値を僅かに超えた。承認者の判断を仰ぐ。

## 判定結果

| 項目 | 結果 | 根拠 |
|---|---|---|
| 3-a 対象 | 合格 | 5 画面 × light / dark × desktop 1280x800 / mobile 390x844 = 20 組を比較した。追加状態として、全ページ撮影 20 組、全展開（`aria-expanded=false` のボタンを順に押す）20 組、analysis のバックテスト・分布タブ 8 組、入力欄の focus 8 組を撮った。DOM の走査は全状態で行い、Tab 走査は 5 画面 × 4 条件（desktop / mobile × light / dark）の 20 回、計 1,348 のフォーカス移動を前後で比べた |
| 3-b 画像（色の差・画素） | **基準超過（要判断）** | 位置ずれのない 12 枚の画素の ΔE（OKLab ×100）の最大は 1.82〜3.47 で、ΔE ≤ 5 を満たす。ただし `corporate-desktop.png` は最大 5.29（68 画素）、`corporate-desktop-dark.png` は最大 5.09（11 画素）で、5 を僅かに超える。場所は x 788〜850・y 293〜303 の紫の文字（グレアム指数カードの「業種内z」）の輪郭の画素で、文字色 purple-600 の変更（要素の色差 3.52）が、アンチエイリアスで混ざった画素で大きく見えたもの。0.0066%（68 / 1,024,000）の画素に限る |
| 3-b 画像（色の差・要素の計算済みの色） | 合格 | 全状態の 3,852 のテキスト要素を前後で比べた。文字色の ΔE の最大は 3.52（purple-600）、背景色は 3.03、枠線色は 3.03。ΔE > 5 の要素は 0 |
| 3-b 位置・寸法の差 | 合格 | 全状態で、x 方向の位置と幅の差は 0（`dx`・`dw` とも 0）。2px を超える y 方向の位置と高さの差は、事前に了承した V4（`text-[11px]` を含む行が低くなる。analysis のランキングの行 -3.3px、バッジ -4.3px）と V5（`space-y` の余白の位置。コンテナの上端 -16px・-24px、下端 +12px・+16px、corporate desktop の累計 +72px）に由来するものだけ。V4・V5 以外の差は 2px 以内（実際は 0） |
| 3-b 目視（差分画像） | 合格 | 20 組の差分画像（橙 = 色の差のみ、赤 = ΔE > 5 または位置ずれ）を目視した。赤が出るのは analysis のランキング行、corporate-mobile の全体の縦ずれ、edinet-list-detail-mobile の縦ずれだけで、いずれも V4・V5 の範囲。了承していない変化はない |
| 3-b 新基準の再現性 | 合格（注記あり） | 撮り直し後に `-Dgroups=playwright` を 2 回実行し、2 回とも 39 件成功。20 枚のうち 19 枚が 0.0000%。`index-desktop` は 2 回とも 0.0004%（4 / 1,024,000 画素）で、許容 0.1% を大きく下回る。変更前の基準でも 1 回、同じ画面が 0.0006% になった（先頭画面の微小なばらつき） |
| 3-c コントラスト（テキスト） | **基準超過（要判断）** | 4.5:1 を新たに割った要素は 0（3,852 要素）。0.3 を超えて下がったのは 1 種類の文字だけ。ダークの バックテストタブの `-4.00%`（`td` / `dd`）の比が 5.435 → 5.107（-0.328）。4.5 は大きく上回っている。基準の「0.3 を超えて下げない」を 0.028 超える |
| 3-c コントラスト（非テキスト） | 合格 | フォーカスリング: ライト blue-600 の対白 5.26（変更前と同じ）。ダーク blue-400 の対 slate-900 は 6.77、対 slate-800 は 5.56（変更前の blue-600 は 3.40 / 2.79）。枠線の色差は最大 3.03 で、色相の近い slate 系・blue 系の 1 段階分 |
| 3-c' ダークのフォーカスリング | 合格 | 推奨 B を実施した。ダークの入力欄・セレクトのリングを blue-400 にした（計算済みスタイル: `0 0 0 1px` の層に blue-400、枠線は slate-600 のまま）。テスト `formControlFocusDark` が守る |
| 3-d フォーカスの視認性 | 合格 | Tab 走査 1,348 のフォーカス移動のうち、フォーカスの表示（outline または 1px 以上のリング）があるものは、変更前 1,348、変更後 1,348（失われたもの 0）。リンクとボタンはブラウザ既定の outline（auto）で、変更前後で同一。差が出たのは入力欄・セレクトだけ: ライトは枠線とリングの ΔE 2.98（blue-600 のパレットの変更）、ダークは リングが blue-600 → blue-400（ΔE 17.05。意図した変更） |
| 3-e ダークモード切替 | 合格 | テスト `darkModeToggleChangesBackground` と `darkModeToggleOverridesOsColorScheme` が成功。OS が light でも dark でも、保存された状態が優先され、切替ボタンで反転する。`@custom-variant dark` を一時的に消すと後者が ΔE=77.71 で失敗することを確かめた |
| 3-f 操作性 | 合格 | 20 条件（5 画面 × desktop / mobile × light / dark）で、変更前後を比べた。コンソールの error・warning は 0 件、CSP 違反（`securitypolicyviolation`）は 0 件（変更前も 0 件）。横スクロール（はみ出し）なし。htmx（検索入力による一覧の更新、バックテスト・分布の fragment）、Alpine（`window.Alpine`、全展開）、Chart.js（canvas 数が前後で一致）、lucide（SVG 数が前後で一致、未置換の `<i data-lucide>` は 0）が前後で同じ結果。button の cursor は `pointer`（`buttonsHavePointerCursor` が成功）。Litepicker はテンプレートから使われておらず（`app.js` が `window.Litepicker` に載せるだけ）、操作の確認はしていない |
| 3-g 見た目の変化の範囲 | 合格 | 変化は V1（色）・V4（行の高さ）・V5（`space-y`）・ダークのフォーカスリング（3-c' の B）の範囲。V2 の予測に反して、corporate の desktop で累計 +72px の下端の伸びが出た（V5 の機構どおりだが、「数 px」より大きい。3 つの `space-y-6` コンテナが末尾に非表示の子を持つため） |
| 3-h テスト変更の承認 | 合格 | 承認済みの範囲で、基準画像 20 枚の撮り直しと `ComputedStyleRegressionTest` の書き換えを行った。`MobileScreenshotRegressionTest` は変更なし（画素ごとの許容差は追加していない） |

## 基準超過（要判断）の 2 件

1. **3-b 画素の ΔE**（`corporate-desktop` 5.29 / `-dark` 5.09、計 79 画素）: 要素の色の差は最大 3.52 で基準を満たしている。画素の値が 5 を超えるのは、紫の文字の輪郭の混ざった画素だけ。
2. **3-c テキストのコントラスト**（ダークの `-4.00%`、比 5.435 → 5.107）: 低下が 0.328 で、基準の 0.3 を超える。比は 5.1 で、4.5:1 を大きく上回る。

どちらも、事前に了承した「彩度の高い色の変化」（V1）が数値の基準を僅かに超えた事例であり、可読性は損なわれていない。受け入れるか、色の指定を変えるか（例: 該当クラスを 1 段濃い色へ）を、承認者が決める。

## 補足の計測

### 撮り直し前の旧基準との比較（20 枚）

「差分率」は、旧基準に対する現行出力の ARGB 完全一致の不一致率（`MobileScreenshotRegressionTest` の判定と同じ）。ダークは背景色が 1 段階違うだけで全画素が不一致になる。
ΔE は画素ごとの OKLab 距離（×100）。「色のみ」は差のある 32px 四方の格子のうち ΔE > 5 の画素が 8 未満のもの、「位置ずれ」はそれ以外。

| 画像 | 差分率 | ΔE 最大 | ΔE 99 パーセンタイル | ΔE > 5 の画素 | 色のみの格子 | 位置ずれの格子 |
|---|---|---|---|---|---|---|
| analysis-desktop-dark.png | 99.5716% | 68.94 | 9.26 | 12205 | 922 | 78 |
| analysis-desktop.png | 3.2033% | 79.33 | 79.27 | 11720 | 273 | 78 |
| analysis-mobile-dark.png | 98.8222% | 68.94 | 27.46 | 8856 | 275 | 76 |
| analysis-mobile.png | 8.6058% | 79.33 | 78.74 | 8400 | 137 | 76 |
| corporate-desktop-dark.png | 99.0257% | 5.09 | 0.79 | 11 | 999 | 1 |
| corporate-desktop.png | 2.5148% | 5.29 | 4.4 | 68 | 261 | 3 |
| corporate-mobile-dark.png | 99.2675% | 76.13 | 68.92 | 90703 | 134 | 217 |
| corporate-mobile.png | 31.8927% | 79.33 | 79.33 | 35255 | 30 | 242 |
| edinet-list-desktop-dark.png | 99.4888% | 1.9 | 0.58 | 0 | 1000 | 0 |
| edinet-list-desktop.png | 1.7847% | 3.08 | 3.03 | 0 | 264 | 0 |
| edinet-list-detail-desktop-dark.png | 98.5249% | 2.62 | 0.58 | 0 | 1000 | 0 |
| edinet-list-detail-desktop.png | 3.0208% | 3.08 | 3.03 | 0 | 424 | 0 |
| edinet-list-detail-mobile-dark.png | 98.3030% | 68.94 | 38.12 | 7368 | 298 | 53 |
| edinet-list-detail-mobile.png | 6.0180% | 79.33 | 79.33 | 7082 | 120 | 53 |
| edinet-list-mobile-dark.png | 98.6918% | 1.82 | 0.77 | 0 | 351 | 0 |
| edinet-list-mobile.png | 4.3471% | 3.08 | 3.03 | 0 | 183 | 0 |
| index-desktop-dark.png | 99.3768% | 2.95 | 0.62 | 0 | 1000 | 0 |
| index-desktop.png | 2.7224% | 3.33 | 3.03 | 0 | 304 | 0 |
| index-mobile-dark.png | 98.8692% | 2.95 | 1.26 | 0 | 351 | 0 |
| index-mobile.png | 5.5146% | 3.47 | 3.03 | 0 | 178 | 0 |

読み方:

- 位置ずれのない 12 枚（index 4、edinet-list 4、edinet-list-detail の desktop 2、corporate の desktop 2）は、色の変化だけ。
- 位置ずれのある 8 枚（analysis 4、corporate-mobile 2、edinet-list-detail-mobile 2）は、V4（analysis のランキングの行）と V5（`space-y`）による縦のずれ。analysis は 3 系の `text-[11px]` の行高さの差で、行ごとに -3.3px ずつ詰まる。corporate-mobile は先頭の余白 24px が消えて全体が詰まる。
- 差分率が 0.1% を超えたのは 20 枚すべて（旧基準のままでは 20 件失敗）。

### 段階ごとの画像テストの失敗数

[stages.md](stages.md) を参照。

### 前後の挙動の比較

20 条件（5 画面 × desktop / mobile × light / dark）で、コンソールの error・warning、CSP 違反、横スクロール、htmx・Alpine・Chart.js・lucide の結果が、変更前後で一致した（変更前後とも error・warning・CSP 違反は 0 件）。

### 計算済みスタイルのテストの許容差

`ComputedStyleRegressionTest` の色の比較は、OKLab ×100 の ΔE ≤ 2.0。パレットの定数は、ビルドした `app.css` の `--color-*` の値と一致することを確かめた。半透明色は、alpha（±0.02）と白地に重ねた色（ΔE ≤ 2.0）で比べる。alpha を逆算して通常の色と同じ方法で比べると、alpha 0.1 の背景で ΔE 2.18 になった（8 ビットの丸めが alpha で割られて拡大されるため）ので、この方式にした。
