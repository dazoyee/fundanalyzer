# 段階 ④ RestTemplate から RestClient への移行 証跡

実行環境: OpenJDK 25（Homebrew `openjdk@25`）/ Spring Boot 3.5.16 / Maven Wrapper。HTTP 実装は Apache HttpClient 5（`HttpComponentsClientHttpRequestFactory`、版は Boot の管理版 5.5.2）。

## 結果の要約

| 条件 | 結果 |
|---|---|
| 合格条件 1（既存 4 テストの引き継ぎ） | 通る（`EdinetClientTest#list_redirect`・`#acquisition_redirect`、`EdinetCodeListClientTest#rejectsRedirectWithoutFollowing`、`EdinetResponseErrorHandlerTest#treatsRedirectAsErrorWithoutFollowingIt`。本番の Bean 生成（`new AppConfig().restClientEdinet(...)` ほか）を使い、断言は同じ） |
| 合格条件 2（T-RC 1・2） | 301・302・303・307・308 × list・acquisition・codelist の 15 件が通る（`EdinetRedirectNotFollowedTest`） |
| 合格条件 3（変更実験） | 下記。専用テストが落ちることを確認し、元に戻した |
| 合格条件 4（T-RF） | 移行前（RestTemplate）と移行後（RestClient）で同じ期待値のまま通る（EDINET 31 件、jsoup 13 件） |
| 合格条件 4-2（T-RC 6） | 通る。移行前の現状との差は下記 |
| 合格条件 5（`okhttp` が main に無い） | `dependency:tree` で `okhttp`・`okio`・kotlin はすべて `test` スコープのみ。`httpclient5` 5.5.2（`httpcore5` 5.3.6）は `compile` |
| 止まる条件（read タイムアウトの意味） | HTTP 実装を Apache HttpClient 5 に決めて解消（下記「採用理由」）。`EdinetReadTimeoutSemanticsTest` は移行前と同じ期待値で通る |
| C1 | `./mvnw -B clean test -DexcludedGroups=playwright` 全件成功（1067 件。段階 ③ の 977 件 + 追加 90 件） |
| C2 | `./mvnw -B clean package -DskipTests` BUILD SUCCESS（`target/fundanalyzer-2.5.23-SNAPSHOT.jar`） |
| C3 | PMD 2111（基準 2111）、CPD 48（48）、SpotBugs 170（170）、Checkstyle 4593（基準 4593。下記） |
| C4 | dev 起動（`spring-boot:run`）で Flyway 33 本を適用（v1.0.4）、`/actuator/health` が UP、`/v3/index` が 200。プロセスは停止済み |

## HTTP 実装の採用理由（Apache HttpClient 5）

設計書の既定は JDK HttpClient だったが、読み取りタイムアウトの意味が従来（OkHttp）と異なるため、Apache HttpClient 5 を採る。

JDK HttpClient のリクエストタイムアウト（`JdkClientHttpRequestFactory#setReadTimeout`）は、リクエスト開始から本文を読み終えるまでの全体の時間に効く。OkHttp の `readTimeout` と Apache HttpClient 5 の `ConnectionConfig#setSocketTimeout` は、ソケットの無通信時間で測る。

| 場面 | OkHttp | JDK HttpClient | Apache HttpClient 5 |
|---|---|---|---|
| 応答ヘッダが返らない | 失敗 | 失敗 | 失敗 |
| 本文の受信が途中で止まる | 失敗 | 失敗 | 失敗 |
| 受信は進んでいるが全体が設定値を超える（4000 バイトを 100ms ごとに 500 バイト、設定値 300ms） | 成功 | 失敗（約 347ms で `closed`） | 成功 |

- EDINET の書類ダウンロード（30 秒）とコードリスト（60 秒）で、受信が進んでいる長い zip が全体時間で打ち切られない挙動（設計書 T-RC 3）を保つには、無通信時間で測る実装が要る。
- Apache HttpClient 5 は Spring Boot が公式にサポートする実装で、依存は Boot の管理版を使う（自作の仕組みは不要）。
- JDK HttpClient は標準ライブラリだが、上の差により採らない。

設定（Framework 7 でも残る API のみ）:
- 接続タイムアウトと読み取りタイムアウトは `ConnectionConfig`（`setConnectTimeout`、`setSocketTimeout`）に設定し、`PoolingHttpClientConnectionManagerBuilder#setDefaultConnectionConfig` で渡す。`HttpComponentsClientHttpRequestFactory` の非推奨の setter は使わない。
- 接続先ごと（EDINET・codelist・jsoup）に別の `HttpClient` と接続プールを作る（プールの設定は既定）。
- EDINET と codelist は `disableRedirectHandling()`。jsoup は既定のリダイレクト追従。
- `disableAutomaticRetries()`: Apache HttpClient は既定で冪等リクエストと 503 を自動再試行するため、無効にする。再試行は `RetryTemplate` が担い、試行回数（サーバのリクエスト数）を変えないため。無効にしないと jsoup の 503 のテストが落ちた。

## 変更

| ファイル | 変更 | 理由 |
|---|---|---|
| `AppConfig` | `RestTemplate` の Bean 3 つ（`restEdinet`・`restEdinetCodeList`・`restJsoup`）を `RestClient` へ。メソッド名は `restClientEdinet`・`restClientEdinetCodeList`・`restClientJsoup`。Bean 名は同じ。接続先ごとの connect / read タイムアウトは `RestClientProperties` から取る | 設計書のとおり |
| `AppConfig`（EDINET 2 つ） | `disableRedirectHandling()`、`baseUrl`、`defaultStatusHandler(is3xxRedirection, ...)` | リダイレクト非追従と、3xx を失敗にする仕様の維持 |
| `AppConfig`（jsoup） | 既定のリダイレクト追従、User-Agent の既定ヘッダ、`DefaultUriBuilderFactory`（`URI_COMPONENT`） | リダイレクト追従と User-Agent の維持。組み立て済みの URL を文字列で渡すため、展開後にエンコードする方式を選んだ |
| `EdinetResponseErrorHandler` | `DefaultResponseErrorHandler` の継承をやめ、`handleRedirect`（`defaultStatusHandler` 用）と `requireSuccess`（`exchange` 用）の静的メソッドにした。`sanitizeLocation` と `locationOf` は同じ | RestClient の `exchange` は既定のステータス処理を適用しないため、本文を自前で読む `acquisition` とコードリストでは `requireSuccess` で同じ失敗にする。4xx・5xx は `HttpClientErrorException.create` / `HttpServerErrorException.create` で投げ、`retrieve` と同じ型にする |
| `EdinetClient` | `RestTemplate` から `RestClient`。list は `retrieve().body(...)`、acquisition は `exchange`。`HttpStatusCode.valueOf(NNN) == e.getStatusCode()` の 8 箇所を `e.getStatusCode().value() == NNN` へ | 設計書のとおり。調査の「7 箇所」の数え直しでは 8 箇所（list 3、acquisition 5）。分岐の意味は変えていない |
| `EdinetCodeListClient`、`JsoupClient` | 同上 | 同上 |
| `CacheConfig`、`AccessLogFilter`、`FundanalyzerNotExistException` | `org.jetbrains.annotations.NotNull` を削除 | `okhttp` を main から外すと kotlin 経由の `annotations` が消えるため。`org.jspecify` は Spring Framework 6.2 の依存ではないので、注釈の削除を選んだ（いずれも override・可変長引数で、実行時の意味はない） |
| `pom.xml` | `httpclient5` を Boot の管理版で追加。`okhttp` を `test` スコープへ（`mockwebserver` 4.10.0 が必要とするため残す） | 合格条件 5 |

`spring-retry` の `RetryTemplate`、Resilience4j の設定、`EdinetClient` の catch 分岐の意味、クリーンアーキテクチャの依存方向は変えていない。

## テストの引き継ぎ・書き換え（既存の断言は緩めていない）

| テスト | 書き換え | 理由 |
|---|---|---|
| `EdinetClientTest`、`JsoupClientTest` | `Mockito.spy(RestTemplate)` と `verify(restTemplate, times(n)).getForObject / execute` を、`assertEquals(n, server.getRequestCount())` に置換 | `RestClient` は流れるような API（`get().uri().retrieve()`）で、呼び出し回数を `verify` できない。1 回の試行が 1 リクエストなので、モックサーバが受けたリクエスト数で同じ回数を確かめる（実際に通信した回数を数えるため、同等以上に厳密） |
| `EdinetResponseErrorHandlerTest` | `request` 内の自前 `createRestTemplate()`（OkHttp）を、本番の `AppConfig#restClientEdinet` で作る RestClient へ | 合格条件 1。断言は同じ |
| `EdinetCodeListClientTest` | `setUp` の自前 OkHttp + `RestTemplate` を、本番の `AppConfig#restClientEdinetCodeList` へ | 同上 |
| `AppConfigTest` | `MockRestServiceServer`（RestTemplate 専用）での User-Agent 確認を、`MockWebServer` で実際のリクエストヘッダを確認する形へ。User-Agent 空のときの確認は、`getInterceptors().isEmpty()`（RestTemplate の内部）から、ヘッダが送られないことの確認へ | `RestClient` はインターセプタの一覧を公開しないため。確認する性質（既定ヘッダを付ける / 付けない）は同じ |

## 追加したテスト

| テスト | 件数 | 内容 |
|---|---|---|
| `EdinetFailureCharacterizationTest`（list / acquisition / codeList） | 31 | 200・404・401・403・500・400・読み取りタイムアウト・Content-Type 不正・zip 以外・302・接続拒否の各場面で、`FundanalyzerRestClientException` のメッセージ・原因の型・HTTP ステータス、サーキットブレーカーの失敗記録回数、サーバのリクエスト数 |
| `EdinetFailureCharacterizationTest.apiKeyLeak` | 24 | 接続拒否・読み取りタイムアウト・接続タイムアウト・302・404・500・401 で、例外の連鎖（メッセージとスタックトレース）と INFO 以上のログに API キー（ダミー値）が出ない。DEBUG ログにも出ない（10 件、移行後に追加） |
| `JsoupFailureCharacterizationTest` | 13 | 200・Content-Type 不正・空本文・400/401/404/500/503・読み取りタイムアウト・接続拒否・302 追従と User-Agent、サーキットブレーカー open とレートリミッター超過で再試行しない（T-RF と T-RC 4） |
| `EdinetRedirectNotFollowedTest` | 15 | 301・302・303・307・308 × list・acquisition・codelist。試行回数どおりのリクエスト数、移転先は要求されない、メッセージ・原因・ヘッダ・本文・ログに生の Location・クエリ・フラグメント・本文・API キーが無い、zip が保存されない |
| `RestClientTimeoutTest` | 3 | EDINET（200ms）・codelist（3 秒）・jsoup（200ms）がそれぞれの読み取りタイムアウトで効く（800ms 遅れる応答に対して失敗 / 成功 / 失敗） |
| `EdinetReadTimeoutSemanticsTest` | 2 | 受信が進んでいれば全体時間が設定値を超えても成功する / 本文が止まれば失敗する（移行前と同じ期待値） |

移行前（RestTemplate + OkHttp）に通した特性化は、`EdinetFailureCharacterizationTest` の 31 件、`apiKeyLeak` の 14 件（INFO 以上）、`JsoupFailureCharacterizationTest` の 13 件、`EdinetReadTimeoutSemanticsTest` の 2 件。いずれも全件成功した。T-RF は例外の型（`RestClientResponseException` / `ResourceAccessException` / `UnknownContentTypeException`）まで確かめており、RestClient も同じ型で失敗を返すことを確認した（クライアントの catch 分岐の変更は不要）。

## T-RC 6: API キーの露出（移行前の現状との差）

- 移行前:
  - 例外のメッセージ・原因・スタックトレース、INFO 以上のログには API キーが出ない（`RestTemplate` は I/O 例外のメッセージから URL のクエリを除く）。
  - **DEBUG ログでは出る**: `org.springframework.web.client.RestTemplate` が DEBUG で `HTTP GET <クエリ付き URL>` を出力し、`Subscription-Key` の値がそのまま含まれていた。本番のルートロガーは `info`（`log4j2-spring.xml`）のため通常は出ないが、DEBUG を有効にすると API キーがログに残る現状の問題だった。
- 移行後（Apache HttpClient 5）:
  - 例外・INFO 以上のログには API キーが出ない（移行前と同じ）。
  - **DEBUG ログでは出る**: `org.apache.hc.client5.http.impl.classic.MainClientExec`（`executing GET <クエリ付き URL>`）、`org.apache.hc.client5.http.headers`、`org.apache.hc.client5.http.wire` が、リクエスト行と、3xx 応答の `Location` ヘッダ（クエリ付きの生の移転先）を出力する。移行前の `RestTemplate` と同じ種類の露出。
  - 対処: `log4j2-spring.xml` と `log4j2-spring-dev.xml` に `<Logger name="org.apache.hc" level="warn"/>` を追加し、ルートが DEBUG でもこのロガーは出さないようにした。`Log4j2ConfigTest`（2 件）が、両ファイルでこのロガーが warn 以上であることを確かめる。DEBUG ログの検査（`EdinetFailureCharacterizationTest` の 10 件）は、アプリケーション側のログに API キーが出ないことを確かめ、`org.apache.hc` は上の設定で守るため対象から外している。`logging.level.org.apache.hc` を DEBUG に上書きすると露出するため、運用では上書きしない。
- 接続タイムアウトの確認は、到達できないアドレス（`10.255.255.1`）で行った。環境によって接続タイムアウトまたはネットワーク到達不能のどちらかになるが、どちらも API キーは出ない。
- ログの収集（`LogCapture`）は、テスト用サーバ（`okhttp3.mockwebserver`）が自分で出す DEBUG ログ（受けたリクエストの URL を含む）を除く。クライアントのログではないため。

## 変更実験（合格条件 3）

`edinetRestClient` のファクトリを、リダイレクト無効（`requestFactory(settings, false)`）から追従（`true`）に一時的に替えて実行した（作業用ログ `s4-experiment-redirect-follow.log`）。実験後に元へ戻し、`false` が 1 箇所であることを確認した。

- `EdinetClientTest#list_redirect`: 失敗（移転先がメッセージに無い）
- `EdinetClientTest#acquisition_redirect`: 失敗
- `EdinetCodeListClientTest#rejectsRedirectWithoutFollowing`: 失敗
- `EdinetResponseErrorHandlerTest#treatsRedirectAsErrorWithoutFollowingIt`: 失敗（失敗の型が `ResourceAccessException` に変わる）
- `EdinetRedirectNotFollowedTest`: 15 件すべて失敗（追従して試行回数を超える）

合計 19 件が落ち、テストが仕様を守っていることを確認した。元に戻した後は全件成功。

## 静的解析

| 静的解析 | 件数 | 段階 ③ の基準 |
|---|---|---|
| PMD | 2111 | 2111 |
| CPD | 48 | 48 |
| SpotBugs | 170 | 170 |
| Checkstyle | 4593 | 4593 |

Checkstyle は、書き換えた `EdinetResponseErrorHandler` と `AppConfig` の新規行を、既存の書き方に合わせて 80 桁以内に折り返し、private メソッドの Javadoc に `@param` と `@return` を付けて減らし、基準と同数にした。残りは `EdinetClient`（+2）・`EdinetCodeListClient`（+1）の新規行の長さで、既存コードの深いネストに合わせた書き方のため折り返していない。一方、`EdinetResponseErrorHandler` は継承をやめたため HEAD より 3 件少ない。

## 設計と違うことをした点・気付いた点

- HTTP 実装を設計書の JDK HttpClient から Apache HttpClient 5 に変えた（上記「採用理由」）。
- `log4j2-spring.xml` と `log4j2-spring-dev.xml` に `org.apache.hc` を warn に抑えるロガーを追加した（設計書に無い変更。DEBUG での API キー露出の対処）。
- テストの `Mockito.spy` による呼び出し回数の確認を、モックサーバのリクエスト数に置き換えた（上記）。
- `EdinetResponseErrorHandler` は「ハンドラクラスを廃止」ではなく、`ResponseErrorHandler` の継承をやめた静的ヘルパとして残した。`sanitizeLocation` / `locationOf` と、その既存テスト 3 件を引き継ぐため。
- 既存の挙動（変えていない）: 取得途中で受信が止まって失敗すると、`acquisition` は保存先に途中までのファイルが残り、再試行は `FileAlreadyExistsException` を「既に存在」とみなして成功扱いにする（`EdinetClient` の `ResourceAccessException` の分岐。コードの読みによる）。設計書 T-RC 5 の「失敗時にファイルが残らない」は、HTTP エラー・zip 以外・リダイレクトでは満たすが、本文の途中失敗では満たさない。移行の対象外のため変更していない。
- Apache HttpClient 5 の既定の `HttpClientBuilder` は HTTP/1.1 のみを使う（HTTP/2 は別の async クライアント）。従来の OkHttp は https で HTTP/2 を使えたが、EDINET・各サイトのリクエスト数は少なく、機能上の差はない。

## 実行記録

作業用ログは scratchpad に保存した。

| 実行 | ログ |
|---|---|
| 移行前の特性化 | `s4-char1.log`（EDINET）、`s4-char2.log`（jsoup）、`s4-char3.log`（読み取りタイムアウト） |
| 移行後の対象テスト | `s4-mig1.log`、`s4-mig2.log` |
| 変更実験 | `s4-experiment-redirect-follow.log` |
| 変更実験・C1〜C4 | `s4-c1.log`、`s4-c2.log`、`s4-c3.log`、`s4-cs.log`、`s4-run.log`、`s4-deptree.log` |
