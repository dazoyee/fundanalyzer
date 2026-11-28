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
