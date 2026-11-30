# v2.6.1 本番リリースの結果

対象: [T20261129-post-modernize-followups](../T20261129-post-modernize-followups.md)、[T20261129-empty-db-baseline](../T20261129-empty-db-baseline.md)、[T20261129-tailwind4-defaults](../T20261129-tailwind4-defaults.md)、[T20261130-zip-extraction-limits](../T20261130-zip-extraction-limits.md)

## 経過

| 日時（JST） | 内容 | 結果 |
|---|---|---|
| 2026-11-30 08:32 | DB バックアップ（`database-bk`）。jar・`start.bat`・`env`・外部設定を `C:\fundanalyzer\backup\pre-2.6.1` へ退避 | 成功 |
| 2026-11-30 08:35 | Pipeline を `version=2.6.1` で実行（run 46324170701） | 失敗。ヘルスチェックが 200 を得られず、自動で v2.6.0 へロールバック |
| 2026-11-30 09:33（新しい jar の起動時刻） | 修正（起動時の掃除を別スレッドへ切り離す）を develop へマージし、Pipeline を `version=2.6.1` で再実行（run 46329368194） | 成功。全ステップ成功、ロールバックなし |

1 回目の失敗の原因と修正は、設計書の「差し戻し対応履歴」に記す。1 回目の実行で DB への変更は無い（Flyway は適用なし）。

## スモーク確認（2 回目のリリース後）

| 項目 | 結果 |
|---|---|
| `/actuator/info` | version 2.6.1、Java 25.0.5.1 |
| `/actuator/health` | UP |
| サーキットブレーカー | 6 件すべて CLOSED |
| `/actuator/env`・`/actuator/configprops` | 404 |
| 起動 | `Started FundanalyzerApplication in 8.854 seconds` |
| Flyway | 30 件を検証、`No migration necessary`（baseline migration は適用されない） |
| 起動後のログ | ERROR 0 件。WARN 2 件（予想配当利回りの全角「％」を数値に変換できない旨。銘柄詳細の表示時に出る既存の事象） |

## 画面の応答時間

リリース前の値は、v2.6.0 のスモーク確認で測った値（同じ本番データ）。

| 画面 | v2.6.0 | v2.6.1 |
|---|---|---|
| `GET /v3/corporate?code=72030` | 約 20〜27 秒 | 2.3 秒（1 回目）、1.5 秒（2 回目） |
| `GET /v3/analysis` | 約 20〜25 秒 | 0.4 秒（1 回目）、0.1 秒未満（2 回目） |
| `GET /v3/index` | 記録なし | 2.8 秒 |
| `GET /v3/edinet-list` | 記録なし | 0.1 秒 |

合否基準（キャッシュが空のときに 10 秒以内）を満たす。計測は各画面 1〜2 回で、`/v3/index` を先に表示した後の値である（対象企業の一覧のキャッシュが温まった状態を含む）。

## 外部通信を伴う確認

承認を得て、企業一覧の取り込み（`GET /v1/company`）を 1 回実行した。

| 項目 | 結果 |
|---|---|
| EDINET コードリストの取得 | 成功（1.4 秒）。サーキットブレーカー `edinet-codelist` は CLOSED、失敗 0 |
| zip の展開 | 成功。展開先 `C:\fundanalyzer\company` の `EdinetcodeDlInfo.csv` が更新された |
| 既存の zip | `company\zip` 配下 320 ファイルが取り込みの前後で残っている |
| 一時ディレクトリ | 残っていない |
| 会社情報の登録 | 完了（31.8 秒） |

## 確認していないこと

- 書類のダウンロード（EDINET への実リクエスト）と、通信が途中で切れた場合の挙動。定時処理での動作に委ねる
- release ジョブ以外の経路での `actions/checkout@v7` の動作
- 本番の Windows でのフォント描画を含む画面の見た目（応答と HTTP 200 の確認のみ）
- 起動時の掃除が、本番のファイル量で完了するまでの時間
- 定時処理（02:00 の分析、株価取得）での動作

## ロールバックの手段

`C:\fundanalyzer\backup\pre-2.6.1` の `fundanalyzer-2.6.0.jar` を `C:\fundanalyzer\bin\fundanalyzer.jar` へ戻してサービスを再起動する。v2.6.1 は DB のスキーマとデータの形式を変えていないため、jar を戻すだけでよい。
