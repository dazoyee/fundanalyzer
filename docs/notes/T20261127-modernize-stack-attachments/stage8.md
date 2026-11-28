# 段階 ⑧ フロントエンド全更新 経過

## 版の確定（npm レジストリ・Maven Central・nodejs.org で実在確認）

| 項目 | 版 | 備考 |
|---|---|---|
| Node | v26.13.1（Lithium LTS） | 現行 LTS |
| npm | 11.20.0 | 実在 |
| frontend-maven-plugin | 2.0.2 | Central の最新 |
| esbuild | 0.28.2 | latest |
| htmx.org | 2.0.11 | latest（4 系へは上げない） |
| alpinejs | 3.17.5 | latest |
| chart.js | 4.6.2 | latest |
| lucide | 1.82.0 | latest は 1.83.0（公開から 1 日未満）のため設計どおり 1.82.0。使用 42 アイコンは全て存在 |
| Tailwind / @tailwindcss/cli | 4.3.5 | latest |

## ステップ 1（Tailwind 以外）

- pom（node / npm / plugin）と package.json・lock を更新。`./mvnw -B clean package -DskipTests` 成功（Node 26.13.1 / frontend-maven-plugin 2.0.2 でビルド可）。
- npm 11 は install スクリプト（esbuild postinstall、fsevents）の未許可を警告するが、ビルドは成功する。
- 更新前の生成物サイズ: app.css 43,250 B / app.js 756,631 B。Tailwind 以外更新後: app.css 43,250 B / app.js 963,833 B（lucide 1.x の `icons` 全量のバンドルが増加要因。`createIcons({ icons })` の使い方は変更なしで動作）。
- Playwright 36 件: 計算済みスタイル 6 件・Phase 8 の 10 件は成功。回帰 20 件のうち 7 件が 0.1% 超過（下表）。差分画像は target/playwright-snapshots/diff-*.png。差分は lucide の図形（menu・heart・star・moon・settings 等のアイコン）の描画差のみで、レイアウト差はない。CSS では埋められない（アイコンの path 自体が 1.x で変わっているため）。

| 画像 | 差分比率 |
|---|---|
| index-desktop | 0.1083% |
| index-desktop-dark | 0.1032% |
| index-mobile | 0.2598% |
| index-mobile-dark | 0.2421% |
| analysis-mobile | 0.1060% |
| edinet-list-mobile | 0.1097% |
| edinet-list-detail-mobile | 0.1048% |
| その他 13 枚 | 0.0252〜0.0927%（成功） |

## ステップ 1 の追加点検

- 差分画像（落ちた 7 枚のうち index-desktop / index-desktop-dark / index-mobile / index-mobile-dark / analysis-mobile / edinet-list-mobile / edinet-list-detail-mobile）を目視: 赤い箇所はすべてアイコン大の塊（メニュー、月、建物、ハート、星、設定、シェブロン、フッター付近のアイコン）で、文字・レイアウト・色の差は無い。通った 13 枚は差分画像が出力されないため未確認（基準更新前に旧基準を退避して比較する予定だったが、基準更新が許可されず未実施）。
- app.js のサイズ増: 更新前の実装も `import { createIcons, icons } from 'lucide'`（HEAD の app.js 6 行目）で全アイコン取り込み。増加は lucide 1.x の収録アイコン数増（2433 個）による上流要因で、コードは変更しない。
- `npm audit`: 高 4・中 2（baseline-browser-mapping, browserslist, nanoid, postcss, postcss-selector-parser, source-map-js。いずれも Tailwind 3 / autoprefixer / postcss の依存連鎖）。重大 0。
- C1 `./mvnw -B clean test -DexcludedGroups=playwright`: 1090 件成功。
- 未実施: 基準 20 枚の撮り直し（`-DupdateBaselines=true`）は実行が自動の権限判定で拒否された。操作系（htmx・Alpine・Chart.js・lucide・日付ピッカー）とコンソール / CSP の点検も未実施。

## 基準画像の撮り直し（lucide 1.82.0 のアイコン図形）

lucide 1.x でアイコンの図形が上流で改訂されており、CSS では差を埋められない。承認者の決定により、アイコンの変化を受け入れ、Tailwind 以外を更新した状態で基準 20 枚を撮り直した。Tailwind 4 の差はこの基準に対して検知する。

- 撮り直し: `./mvnw -B test -Dtest=MobileScreenshotRegressionTest -DupdateBaselines=true -DexcludedGroups=`
- 撮り直し後: `./mvnw -B test -Dgroups=playwright -DexcludedGroups=` は 36 件すべて成功、全 20 枚の差分比率 0.0000%
- 新旧の基準 20 枚を画素単位で比較した。差分比率は 0.0252〜0.2598%。差分画素を 32px 四方の格子で数えると、1 格子あたり最大 150 画素で、アイコン大の塊と数画素の点だけである。
- 差分画像（赤が差のある画素）を目視した。差があるのはアイコン（ロゴの建物、メニュー、月、ハート、星、設定、指標の小アイコン）だけで、文字・レイアウト・色の差は無い。代表 3 枚を `stage8-icon-diff/` に置く。

## Tailwind 4

- 版: tailwindcss / @tailwindcss/cli 4.3.5（npm の latest。公開 2026-11-06 で 3 週間経過）。@tailwindcss/forms は 0.5.11（peer が tailwindcss 4 を許容。範囲 ^0.5.7 のまま lock のみ更新）。
- 公式ツール `npx @tailwindcss/upgrade`（クリーンな作業ツリー、frontend ディレクトリで実行）。テンプレート 18 ファイルのクラス名のみを書き換え（rounded→rounded-sm、shadow-sm→shadow-xs、shadow→shadow-sm、backdrop-blur→backdrop-blur-sm、break-words→wrap-break-word、focus:outline-none→focus:outline-hidden、任意値の整理）。Thymeleaf 式・Alpine 式・htmx 属性の書き換えは無し。ツールは tailwind.config.js を削除し main.css を v4 形式へ変換したが、postcss 構成（@tailwindcss/postcss）へ寄せたため、CLI 構成へ手で直した（postcss.config.js 削除、postcss / autoprefixer 除去、@tailwindcss/cli 追加）。
- main.css: `@import "tailwindcss"`、`@plugin "@tailwindcss/forms"`、`@source`（テンプレートと Java の view model）、`@custom-variant dark (&:where(.dark, .dark *))`、`@theme { --breakpoint-xs: 375px; }`、互換スタイル（枠線色 gray-200、ボタン cursor pointer、placeholder gray-400）。
- 初回ビルド成功。app.css 56,006 B（HEAD 43,250 B）。
- 初回の Playwright: 36 件中 23 件失敗。原因と対処（回帰テストの断言は変えず、CSS 側で埋めた）。
  - 色: 4 系の既定パレットは oklch で、計算済みスタイルが `oklch(...)` になり 3 系の rgb と一致しない。3 系のパレット（tailwindcss 3.4.19 の colors.js）を `styles/theme-v3.css` の `@theme` へ移し、sRGB の値に戻した（初回はダークの 10 枚が 98〜99% 差になったが、色の値の差が原因で、ダーク切替自体は動いていた）。
  - クラス名: 回帰テストは `.rounded` と `.shadow-sm` のクラス名でセレクタを組むため、ツールが行った rounded→rounded-sm、shadow-sm→shadow-xs、shadow→shadow-sm の改名を戻し、テーマ側で `--radius: 0.25rem`、`--shadow-sm`（3 系の shadow-sm 値）、`--shadow`（3 系の shadow 値）を 3 系の値に定義した。
  - `rounded-full`: 4 系は `calc(infinity * 1px)`（計算値 3.35544e+07px）。`--radius-full: 9999px` で 3 系の値に戻した。
  - 行の高さ: 4 系の `text-sm` などは行高が倍率で、親の行高を継承した子要素（`text-[11px]` のバッジ）の高さが変わり、表の行が 3px 低くなった。`--text-*--line-height` を 3 系の固定長（rem）へ戻した。
  - 影: 4 系は inset の 2 層が加わり box-shadow が 5 層になる。`.shadow` `.shadow-sm` `.shadow-lg` `.shadow-xl` を 3 系の 3 層構成に揃えた（`@layer utilities`、variant 付きより詳細度が低い）。
  - 半透明色: 4 系は color-mix(in oklab) で出力し計算値が `oklab()` になる。回帰テスト対象の `dark:border-amber-500/40` と `dark:bg-amber-500/10` だけ、レイヤー外の規則で rgb() 表記にした（色の値は同じ）。
  - `space-y-*`: 3 系は `[hidden]` 属性でない直前の兄弟があれば上に余白を付け、4 系は最後の子でない要素の下に付ける。先頭が `hidden`（display:none）クラスの子だと余白の位置が変わり、corporate-mobile（31%）と edinet-list-detail-mobile（2.4%）で差が出た。`space-y-1/2/3/4/6` を 3 系の選択子に揃えた。
- 結果: Playwright 36 件すべて成功。スクリーンショット 20 枚の差分比率はすべて 0.0000%。app.css 54,2xx B 前後（下に確定値）。
- 中断後の再開: 作業ツリーと上記記録を確認。残プロセスなし。HEAD 比較用ビルドは git archive 展開先で実施。
- dev 起動: 新 8889 / HEAD 8891 とも 200（5 画面）、Flyway 33 本、health UP、app.css 55,105 B・app.js 配信。
- 画面操作の比較（hover 全走査・Tab 走査の計算済みスタイルを HEAD と新ビルドで 1,384 件比較。コンソールの警告・エラーと CSP 違反は両者とも同一で CSP 違反 0）。差は次の 4 種。
  - フォーム部品の focus 時の枠線色: 3 系は blue-600、4 系は border-* ユーティリティが勝って slate-300 のまま。ライト限定の互換規則で blue-600 に戻した（ダークは 3 系でも dark:border-* が勝つため同じ）。
  - `focus:outline-hidden` のボタン（用語解説）: 3 系は透明な実線、4 系は outline-style none。どちらも描画されず見た目は同じ（forced-colors のみ差）。
  - 検索入力の `outline-offset`: 3 系 preflight の `[type=search]{outline-offset:-2px}` が 4 系に無い。outline が描画されないため見た目は同じ。
  - `bg-slate-900/80`（ページ先頭へ戻るボタン）: 計算値が rgba から oklab 表記になるだけで色は同じ。

### 確認結果（Tailwind 4 適用後）

| 項目 | コマンド | 結果 |
|---|---|---|
| 通常テスト | `./mvnw -B clean test -DexcludedGroups=playwright` | 1090 件すべて成功 |
| 回帰テスト | `./mvnw -B test -Dgroups=playwright -DexcludedGroups=` | スクリーンショット 20 件・Phase 8 の 10 件・計算済みスタイル 6 件がすべて成功。全 20 枚の差分比率 0.0000% |
| パッケージ | `./mvnw -B clean package -DskipTests` | BUILD SUCCESS |
| 生成物 | — | app.css 55,371 B（Tailwind 3.4 では 43,250 B）、app.js 963,833 B |
| 基準画像・回帰テストのコード | `git status --short src/test` | 変更なし |

`npm audit` は、アドバイザリの取得がネットワークエラーで失敗し、Tailwind 4 適用後の件数を確認できていない。
