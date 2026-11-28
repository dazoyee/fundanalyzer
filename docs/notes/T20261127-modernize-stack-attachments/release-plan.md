# 本番リリース計画（技術スタック更新）

本番サーバ HP-PAVILION の読み取り専用の調査（2026-11-28）に基づく。各手順の実行前に承認を得る。

## 調査で確かめた前提

| 項目 | 事実 |
|---|---|
| 稼働版 | v2.5.22（health UP）。往復検証の旧版と同じ |
| Java の指定 | `start.bat` は PATH 上の `java` を使う。システム PATH の先頭は Corretto 17 |
| システムの Java を切り替えたとき影響を受けるもの | fundanalyzer サービスと、self-hosted runner の release ジョブ（サーバの JAVA_HOME / PATH でビルドする）。orbit と zipkin は JDK をフルパスで指定しており影響を受けない |
| JVM 引数 | `-Xms1g -Xmx1g -XX:+UseG1GC -XX:+UseStringDeduplication -XX:MaxMetaspaceSize=256m` ほか。`-javaagent` は無い。Java 25 で起動できることを手元で確認済み |
| プロキシ | 無し（直接接続） |
| runner | 2.338.2（node24 の action の要件 2.327.1 以上を満たす） |
| DB | MariaDB 10.7.3。fundanalyzer の DB は約 2.6GB。`mariadb-dump.exe` あり。週次バックアップの最新は 2026-11-22 |
| 資源 | メモリ総量 15.8GB・空き約 2.7GB。C: の空き約 749GB |
| 定時処理 | 毎日 02:00 に分析処理、日曜 08:00 に DB バックアップ |

## 旧版への戻しやすさ

- 旧版 v2.5.22 の jar は、Java 25 でも起動する（本番と同じ JVM 引数、dev プロファイルで起動・health UP・`/v3/index` 200 を手元で確認）。したがって、JDK を 25 に切り替えた後でも、ワークフローの自動ロールバック（jar だけを戻す）で旧版へ戻せる見込みである。prod プロファイルと Windows では未確認のため、JDK 17 は削除せず残し、JDK ごと戻す手順も用意する。
- 旧版 v2.5.22 は、新版が書き込んだ後の MariaDB 10.7.3 でそのまま起動する（往復検証で確認）。前提は、v2.5.22 以降にマイグレーションの追加・変更が無いこと。したがって、戻すときに DB の復元は不要である。念のため、切替の直前に論理バックアップを取る。

## 手順

| 順 | 作業 | 変更が及ぶ範囲 |
|---|---|---|
| 1 | `feature/modernize-stack` を develop へマージして push | GitHub（develop） |
| 2 | 「CI のみ」を実行（`workflow_dispatch`、version 空欄、develop）。Java 25 の CI が通ることを確かめる | GitHub Actions（本番に影響なし） |
| 3 | サーバへ JDK 25 を導入（JDK 17 は残す） | サーバ（新しいディレクトリの追加のみ） |
| 4 | サーバで予行ビルド（別ディレクトリへ clone し、JDK 25 を指定して `mvnw.cmd clean package -DskipTests`）。`git.properties` の内容も確かめる | サーバ（作業用ディレクトリのみ。サービスに影響なし） |
| 5 | DB の論理バックアップ（`mariadb-dump`）、`start.bat`・`env`・現行 jar・現在の JAVA_HOME / PATH の値を退避 | サーバ（バックアップの追加のみ） |
| 6 | システムの JAVA_HOME / PATH を JDK 25 へ切り替え、runner サービスを再起動 | サーバ（環境変数、runner） |
| 7 | リリースのワークフローを実行（version 指定）。main へのマージ・タグ・ビルド・サービス停止・jar 差し替え・起動・ヘルスチェック・develop への版上げまで自動 | GitHub（main・タグ・develop）、サーバ（サービス停止を伴う） |
| 8 | スモーク確認 | 読み取りのみ（下記の外部通信を伴う項目を除く） |

- 手順 6 の切替後、手順 7 でサービスが再起動されるまで、稼働中の fundanalyzer は Corretto 17 のまま動き続ける（起動済みのプロセスは環境変数の変更を受けない）。
- 02:00 の分析処理と重ならない時間帯に行う。

## スモーク確認項目

1. `/actuator/info` の版と git の情報、`/actuator/health` が UP、サーキットブレーカーの状態
2. `/actuator/env`・`/actuator/configprops` が公開されていない
3. 画面 5 種（index、corporate、edinet-list、edinet-list-detail、analysis）が 200 で表示される
4. 起動ログに ERROR が無い、`Using generated security password` が出ない、Flyway が検証のみで追加適用をしない
5. 実行中の java が JDK 25 である、メモリ使用量（従来は約 1.07GB）
6. 外部へ出ない管理操作 1 件（ビュー更新）が完了する
7. 外部通信を伴う確認（実行の可否をその場で確認する）: EDINET の提出書類一覧の取得 1 回、書類のダウンロード 1 件、株価の取得 1 銘柄
8. 翌 02:00 の分析処理のログ（スケジューラが直列に動く、ERROR が無い）

## ロールバック

| 状況 | 戻し方 |
|---|---|
| ワークフローのヘルスチェック失敗 | 自動で旧 jar に戻り、サービスが起動する。main とタグは残るため、原因を直して同じ版で再実行するか、main とタグを戻すかをその場で決める（main を戻す push は破壊的な操作のため、その時点で承認を得る） |
| 起動後に不具合が見つかった | サービス停止 → `fundanalyzer.jar.bak`（v2.5.22）を戻す → サービス起動。DB は復元しない |
| 旧 jar が Java 25 で起動しない | 上記に加えて、JAVA_HOME / PATH を退避した値（Corretto 17）へ戻し、runner を再起動してからサービスを起動する |
| DB の内容に問題が出た | 手順 5 の論理バックアップから復元する |

## 試験中に起きたことと再発防止

- 受け入れ試験の画面操作の自動化で、「株価取得」のボタンが 1 回押され、`POST /v1/import/stock/code` が 27 秒間実行された。実装上の通信先は、有効な取得元である日経とみんかぶである。実際のリクエスト数はログに残っておらず確定できない。変化したのは手元のメモリ DB だけである。
- 同じ時期、本番ではみんかぶのサーキットブレーカーが OPEN で、みんかぶ側がアクセスを制限している。
- 再発防止: 画面操作の自動化では、外部通信を伴うエンドポイントを対象から除く。本番のスモーク確認では、外部通信を伴う操作を 1 項目ずつ確認を取ってから実行する。

## 実施結果（2026-11-29）

| 順 | 作業 | 結果 |
|---|---|---|
| 1 | develop へマージして push | 完了（a0ea7a93） |
| 2 | 「CI のみ」（windows-latest、Java 25） | 成功（run 46188654756） |
| 3 | JDK 25 の導入 | Amazon Corretto 25.0.5.1 を公式 zip で `C:\java\jdk25.0.5_1` に配置。SHA-256 の一致を確認。Scoop は SSH 経由で起動できないため使っていない |
| 4 | 予行ビルド | 成功（約 7 分）。通常の clone では `git.properties` が正しいコミットを指す |
| 5 | 退避と DB バックアップ | `C:\fundanalyzer\backup\pre-2.6.0` に jar・`start.bat`・`env`・設定・環境変数の値を退避。DB ダンプは終了結果 0、末尾の完了行あり、19 テーブル、約 1.9GB |
| 6 | Java の切替 | システムとユーザーの `JAVA_HOME`、システムの `PATH` を JDK 25 へ変更し、runner を再起動 |
| 7 | リリース（1 回目、run 46191515032） | ヘルスチェック失敗 → 自動で v2.5.22 に戻り、正常稼働を確認。原因は、サービスが OS の再起動まで古い `PATH` を使い、新しい jar が Java 17 で起動されたこと（GC ログの版で確認） |
| 7 | リリース（2 回目、run 46193631748） | サーバの `start.bat` の `java` を JDK 25 のフルパスに変えて再実行し、全ステップ成功。ロールバックなし |
| 8 | スモーク確認 | 下表 |

| 確認項目 | 結果 |
|---|---|
| 版と実行環境 | `/actuator/info` は 2.6.0、Java 25.0.5.1。プロセスは `C:\java\jdk25.0.5_1\bin\java.exe` |
| health | UP。サーキットブレーカー 6 件はすべて CLOSED |
| 公開範囲 | `/actuator/env`・`/actuator/configprops` は 404 |
| 起動ログ | 約 20 秒で起動。Flyway は 29 件を検証し、追加適用なし（スキーマ 0.4.8）。ERROR 0 件 |
| 画面 | index・edinet-list・app.css・app.js は 200。corporate と analysis は 200 だが約 20〜25 秒かかる。corporate は旧版のログでも 20〜27 秒で、今回の変更による劣化ではない。analysis の旧版での所要時間は記録が無く比較できていない |
| 管理操作 | `GET /v1/update/edinet/view` が受け付けられ、非同期処理がスレッド `task-1` で実行された |
| メモリ | 起動直後 839MB、操作後 1049MB（旧版は約 1066MB） |
| 外部通信を伴う確認（EDINET の一覧取得・書類ダウンロード・株価取得） | 未実施 |
| 翌 02:00 の分析処理 | 未確認 |
