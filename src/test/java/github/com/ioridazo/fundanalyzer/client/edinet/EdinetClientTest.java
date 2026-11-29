package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionType;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListType;
import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.client.RestClient;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;

@Timeout(10)
class EdinetClientTest {

    private static final String CIRCUIT_BREAKER_EDINET = "edinet";

    private static MockWebServer server;
    private RestClient restClient;
    private RetryTemplate retryTemplate;
    private CircuitBreakerRegistry circuitBreakerRegistry;
    private RateLimiterRegistry rateLimiterRegistry;

    private EdinetClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();

        this.restClient = new AppConfig().restClientEdinet(properties());
        this.retryTemplate = new AppConfig().retryTemplateEdinet(properties());
        this.circuitBreakerRegistry = new CircuitBreakerRegistry.Builder().build();
        this.rateLimiterRegistry = new RateLimiterRegistry.Builder().build();
        this.client = Mockito.spy(new EdinetClient(
                restClient,
                retryTemplate,
                circuitBreakerRegistry,
                rateLimiterRegistry
        ));
        this.client.subscriptionKey = "subscriptionKey";

        Mockito.clearInvocations(client);
        Mockito.reset(client);
    }

    @AfterEach
    void after() throws IOException {
        server.shutdown();
    }

    @Nested
    class list {

        @DisplayName("list : EDINETの書類一覧APIでパラメータのみを取得する")
        @Test
        void list_ok_DEFAULT() throws InterruptedException {
            var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            var json = """
                    {
                      "metadata":{
                        "title":"提出された書類を把握するための API",
                        "parameter":{
                          "date":"2019-04-01",
                          "type":"1"
                        },
                        "resultset":{
                          "count":1
                        },
                        "processDateTime":"2019-04-01 13:01",
                        "status":"200",
                        "message":"OK"
                      }
                    }""";

            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json; charset=utf-8")
                    .setBody(json));

            var actual = assertDoesNotThrow(() -> client.list(parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents.json?date=2019-04-01&type=1&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );

            assertAll("EdinetResponse",
                    () -> assertAll("Metadata",
                            () -> assertEquals("提出された書類を把握するための API", actual.metadata().title()),
                            () -> assertAll("Parameter",
                                    () -> assertEquals("2019-04-01", actual.metadata().parameter().date()),
                                    () -> assertEquals("1", actual.metadata().parameter().type())
                            ),
                            () -> assertAll("ResultSet",
                                    () -> assertEquals("1", actual.metadata().resultset().count())
                            ),
                            () -> assertEquals("2019-04-01 13:01", actual.metadata().processDateTime()),
                            () -> assertEquals("200", actual.metadata().status()),
                            () -> assertEquals("OK", actual.metadata().message())
                    )
            );
        }

        @DisplayName("list : EDINETの書類一覧APIで提出書類一覧を取得する")
        @Test
        void list_ok_GET_LIST() throws InterruptedException {
            var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.GET_LIST);

            var json = """
                    {
                      "metadata":{
                        "title":"提出された書類を把握するための API",
                        "parameter":{
                          "date":"2019-04-01",
                          "type":"2"
                        },
                        "resultset":{
                          "count":2
                        },
                        "processDateTime":"2019-04-01 13:01",
                        "status":"200",
                        "message":"OK"
                      },
                      "results":[
                        {
                          "seqNumber":1,
                          "docID":"S1000001",
                          "edinetCode":"E10001",
                          "secCode":"10000",
                          "JCN":"6000012010023",
                          "filerName":"エディネット株式会社",
                          "fundCode":"G00001",
                          "ordinanceCode":"030",
                          "formCode":"04A000",
                          "docTypeCode":"030",
                          "periodStart":"2019-04-01",
                          "periodEnd":"2020-03-31",
                          "submitDateTime":"2019-04-01 12:34",
                          "docDescription":"有価証券届出書（内国投資信託受益証券）",
                          "issuerEdinetCode":null,
                          "subjectEdinetCode":null,
                          "subsidiaryEdinetCode":null,
                          "currentReportReason":null,
                          "parentDocID":null,
                          "opeDateTime":null,
                          "withdrawalStatus":"0",
                          "docInfoEditStatus":"0",
                          "disclosureStatus":"0",
                          "xbrlFlag":"1",
                          "pdfFlag":"1",
                          "attachDocFlag":"1",
                          "englishDocFlag":"0"
                        }
                      ]
                    }""";

            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "application/json; charset=utf-8")
                    .setBody(json));

            var actual = assertDoesNotThrow(() -> client.list(parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents.json?date=2019-04-01&type=2&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );

            assertAll("EdinetResponse",
                    () -> assertAll("Metadata",
                            () -> assertEquals("提出された書類を把握するための API", actual.metadata().title()),
                            () -> assertAll("Parameter",
                                    () -> assertEquals("2019-04-01", actual.metadata().parameter().date()),
                                    () -> assertEquals("2", actual.metadata().parameter().type())
                            ),
                            () -> assertAll("ResultSet",
                                    () -> assertEquals("2", actual.metadata().resultset().count())
                            ),
                            () -> assertEquals("2019-04-01 13:01", actual.metadata().processDateTime()),
                            () -> assertEquals("200", actual.metadata().status()),
                            () -> assertEquals("OK", actual.metadata().message())
                    ),
                    () -> assertAll("",
                            () -> assertEquals("1", actual.results().get(0).seqNumber()),
                            () -> assertEquals("S1000001", actual.results().get(0).docId()),
                            () -> assertEquals("E10001", actual.results().get(0).getEdinetCode().orElseThrow()),
                            () -> assertEquals("10000", actual.results().get(0).secCode()),
                            () -> assertEquals("6000012010023", actual.results().get(0).jcn()),
                            () -> assertEquals("エディネット株式会社", actual.results().get(0).filerName()),
                            () -> assertEquals("G00001", actual.results().get(0).fundCode()),
                            () -> assertEquals("030", actual.results().get(0).ordinanceCode()),
                            () -> assertEquals("04A000", actual.results().get(0).formCode()),
                            () -> assertEquals("030", actual.results().get(0).getDocTypeCode().orElseThrow()),
                            () -> assertEquals("2019-04-01", actual.results().get(0).periodStart()),
                            () -> assertEquals("2020-03-31", actual.results().get(0).getPeriodEnd().orElseThrow()),
                            () -> assertEquals("2019-04-01 12:34", actual.results().get(0).submitDateTime()),
                            () -> assertEquals("有価証券届出書（内国投資信託受益証券）", actual.results().get(0).docDescription()),
                            () -> assertNull(actual.results().get(0).issuerEdinetCode()),
                            () -> assertNull(actual.results().get(0).subjectEdinetCode()),
                            () -> assertNull(actual.results().get(0).subsidiaryEdinetCode()),
                            () -> assertNull(actual.results().get(0).currentReportReason()),
                            () -> assertNull(actual.results().get(0).getParentDocID().orElse(null)),
                            () -> assertNull(actual.results().get(0).opeDateTime()),
                            () -> assertEquals("0", actual.results().get(0).withdrawalStatus()),
                            () -> assertEquals("0", actual.results().get(0).docInfoEditStatus()),
                            () -> assertEquals("0", actual.results().get(0).disclosureStatus()),
                            () -> assertEquals("1", actual.results().get(0).xbrlFlag()),
                            () -> assertEquals("1", actual.results().get(0).pdfFlag()),
                            () -> assertEquals("1", actual.results().get(0).attachDocFlag()),
                            () -> assertEquals("0", actual.results().get(0).englishDocFlag())
                    )
            );
        }

        @DisplayName("list : EDINETの書類一覧APIでエラーが発生したときの挙動を確認する")
        @ParameterizedTest
        @ValueSource(ints = {400, 404, 500, 503})
        void list_FundanalyzerRestClientException(int httpStatus) throws InterruptedException {
            var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            server.enqueue(new MockResponse().setResponseCode(httpStatus));

            var actual = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents.json?date=2019-04-01&type=1&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );

            System.out.println(actual.getMessage());
        }

        @Nested
        class circuitBreaker {

            private RestClient restClient;
            private CircuitBreakerRegistry circuitBreakerRegistry;
            private EdinetClient client;

            @BeforeEach
            void setUp() throws IOException {
                server = new MockWebServer();
                server.start();

                this.restClient = new AppConfig().restClientEdinet(properties());
                this.circuitBreakerRegistry = new CircuitBreakerRegistry.Builder()
                        .withCircuitBreakerConfig(
                                new CircuitBreakerConfig.Builder()
                                        .failureRateThreshold(100)
                                        .permittedNumberOfCallsInHalfOpenState(1)
                                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                                        .slidingWindowSize(2)
                                        .recordException(new EdinetClient.RecordFailurePredicate())
                                        .build()
                        )
                        .build();
                this.client = Mockito.spy(new EdinetClient(
                        restClient,
                        retryTemplate,
                        circuitBreakerRegistry,
                        rateLimiterRegistry
                ));
                this.client.subscriptionKey = "subscriptionKey";

                Mockito.clearInvocations(client);
                Mockito.reset(client);
            }

            @DisplayName("list : HTTPステータス404のときにサーキットブレーカーがオープンすること")
            @Test
            void not_found() {
                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(404));
                server.enqueue(new MockResponse().setResponseCode(404));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("データが取得できません。パラメータの設定値を見直してください。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("list : HTTPステータス500のときにサーキットブレーカーがオープンすること")
            @Test
            void internal_server_error() {
                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(500));
                server.enqueue(new MockResponse().setResponseCode(500));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("EDINET のトップページ又は金融庁ウェブサイトの各種情報検索サービスにてメンテナンス等の情報を確認してください。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("list : HTTPステータス502のときにサーキットブレーカーがオープンすること")
            @Test
            void other_error() {
                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(502));
                server.enqueue(new MockResponse().setResponseCode(502));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("EDINET API仕様書に規定されていないHTTPステータスコードが返却されました。スタックトレースを参考に詳細を確認してください。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("list : 通信タイムアウトのときにサーキットブレーカーがオープンすること")
            @Test
            void timeout() {
                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
                server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("IO系のエラーにより、HTTP通信に失敗しました。スタックトレースを参考に原因を特定してください。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("list : サーキットブレーカーがオープンしないこと")
            @Test
            void bad_request() {
                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(400));
                server.enqueue(new MockResponse().setResponseCode(400));
                server.enqueue(new MockResponse().setResponseCode(400));
                server.enqueue(new MockResponse().setResponseCode(400));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("リクエスト内容が誤っています。リクエストの内容（エンドポイント、パラメータの形式等）を見直してください。"));
                assertEquals("CLOSED", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual2.getMessage()).contains("リクエスト内容が誤っています。リクエストの内容（エンドポイント、パラメータの形式等）を見直してください。"));
                assertEquals("CLOSED", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                // オープンしないからリトライは4回
                assertEquals(4, server.getRequestCount());
            }
        }

        @Nested
        class rateLimiter {

            private RateLimiterRegistry rateLimiterRegistry;
            private EdinetClient client;

            @DisplayName("list : レートリミッターが作動すること")
            @Test
            void rateLimiter_do() {
                rateLimiterRegistry = new RateLimiterRegistry.Builder()
                        .withRateLimiterConfig(
                                new RateLimiterConfig.Builder()
                                        .limitRefreshPeriod(Duration.ofMillis(10000))
                                        .limitForPeriod(1)
                                        .timeoutDuration(Duration.ofMillis(0))
                                        .build()
                        )
                        .build();
                client = Mockito.spy(new EdinetClient(
                        restClient,
                        retryTemplate,
                        circuitBreakerRegistry,
                        rateLimiterRegistry
                ));
                client.subscriptionKey = "subscriptionKey";

                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(200));

                assertDoesNotThrow(() -> client.list(parameter));
                var actual = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertTrue(Objects.requireNonNull(actual.getMessage()).contains("との通信でレートリミッターが作動しました。"));
                assertEquals("edinet", rateLimiterRegistry.rateLimiter("edinet").getName());

                assertEquals(1, server.getRequestCount());
            }

            @DisplayName("list : レートリミッターが作動しないこと")
            @Test
            void rateLimiter_dont() {
                rateLimiterRegistry = new RateLimiterRegistry.Builder()
                        .withRateLimiterConfig(
                                new RateLimiterConfig.Builder()
                                        .limitRefreshPeriod(Duration.ofMillis(10000))
                                        .limitForPeriod(10)
                                        .timeoutDuration(Duration.ofMillis(0))
                                        .build()
                        )
                        .build();
                client = Mockito.spy(new EdinetClient(
                        restClient,
                        retryTemplate,
                        circuitBreakerRegistry,
                        rateLimiterRegistry
                ));
                client.subscriptionKey = "subscriptionKey";

                var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(200));
                server.enqueue(new MockResponse().setResponseCode(200));

                assertDoesNotThrow(() -> client.list(parameter));
                assertDoesNotThrow(() -> client.list(parameter));
                assertEquals(2, server.getRequestCount());
            }
        }

        @DisplayName("list : 通信をリトライする")
        @Test
        void retryable() throws InterruptedException {
            var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents.json?date=2019-04-01&type=1&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );
            assertEquals(2, server.getRequestCount());
            assertEquals(2, circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getMetrics().getNumberOfFailedCalls());
        }
    }

    @Nested
    class acquisitionFile {

        private final AcquisitionRequestParameter parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

        @DisplayName("acquisition : 本文の途中で切断されると、最終名の zip も一時ファイルも残さず例外にする")
        @Test
        void interruptedBody_leavesNoFile(@TempDir final Path tempDir) throws IOException {
            var zip = zipBytes();
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));

            assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(tempDir.toFile(), parameter));

            assertFalse(Files.exists(tempDir.resolve("docId.zip")), "欠けた zip が最終名で残らないこと");
            assertNoPart(tempDir);
        }

        @DisplayName("acquisition : 本文の途中切断は再試行できる失敗（isRetry）として扱う")
        @Test
        void interruptedBody_isRetryable(@TempDir final Path tempDir) throws IOException {
            var zip = zipBytes();
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));

            var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> client.acquisition(tempDir.toFile(), parameter));

            assertTrue(actual.isRetry());
        }

        @DisplayName("acquisition : 一時ファイルの書き込み失敗は再試行できる失敗（isRetry）として扱う")
        @Test
        void writeFailure_isRetryable(@TempDir final Path tempDir) throws IOException {
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zipBytes())));
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zipBytes())));
            // 保存先がディレクトリを作れない（ファイルと衝突）状態にして書き込みを失敗させる
            var blocked = tempDir.resolve("blocked");
            Files.writeString(blocked, "file");
            Mockito.doNothing().when(client).makeDirectory(any());

            var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> client.acquisition(blocked.toFile(), parameter));

            assertTrue(actual.isRetry());
        }

        @DisplayName("acquisition : HTTP 404 は恒久的な失敗（isRetry ではない）のまま")
        @Test
        void notFound_isNotRetryable(@TempDir final Path tempDir) {
            server.enqueue(new MockResponse().setResponseCode(404));
            server.enqueue(new MockResponse().setResponseCode(404));

            var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> client.acquisition(tempDir.toFile(), parameter));

            assertFalse(actual.isRetry());
        }

        @DisplayName("acquisition : 1 回目が途中で切断され、再試行で全量が届くと、完全な zip が最終名で存在する")
        @Test
        void retryAfterInterruption_completeFile(@TempDir final Path tempDir) throws IOException {
            var zip = zipBytes();
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip))
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY));
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip)));

            assertDoesNotThrow(() -> client.acquisition(tempDir.toFile(), parameter));

            assertArrayEquals(zip, Files.readAllBytes(tempDir.resolve("docId.zip")));
            assertNoPart(tempDir);
        }

        @DisplayName("acquisition : 最終名の zip が既にあれば上書きせず成功とする")
        @Test
        void existingFile_notOverwritten(@TempDir final Path tempDir) throws IOException {
            var existing = "existing".getBytes();
            Files.write(tempDir.resolve("docId.zip"), existing);
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zipBytes())));

            assertDoesNotThrow(() -> client.acquisition(tempDir.toFile(), parameter));

            assertArrayEquals(existing, Files.readAllBytes(tempDir.resolve("docId.zip")));
            assertNoPart(tempDir);
        }

        @DisplayName("acquisition : 固定名の古い一時ファイルには触れず（一時名は一意）、取得して最終名へ移す")
        @Test
        void leftoverPart_overwritten(@TempDir final Path tempDir) throws IOException {
            Files.write(tempDir.resolve("docId.zip.part"), "partial".getBytes());
            var zip = zipBytes();
            server.enqueue(new MockResponse().setBody(new okio.Buffer().write(zip)));

            assertDoesNotThrow(() -> client.acquisition(tempDir.toFile(), parameter));

            assertArrayEquals(zip, Files.readAllBytes(tempDir.resolve("docId.zip")));
            assertTrue(Files.exists(tempDir.resolve("docId.zip.part")), "固定名の既存ファイルには触れないこと");
            assertNoPart(tempDir);
        }

        private static void assertNoPart(final Path dir) throws IOException {
            try (var stream = Files.list(dir)) {
                assertEquals(java.util.List.of(), stream.map(p -> p.getFileName().toString())
                        .filter(n -> n.matches(".+\\.zip\\.\\d+\\.part")).toList(), "一時ファイルが残らないこと");
            }
        }

        private static byte[] zipBytes() throws IOException {
            var out = new java.io.ByteArrayOutputStream();
            try (var zos = new java.util.zip.ZipOutputStream(out)) {
                zos.putNextEntry(new java.util.zip.ZipEntry("a.txt"));
                var random = new byte[512 * 1024];
                new java.util.Random(1).nextBytes(random);
                zos.write(random);
                zos.closeEntry();
            }
            return out.toByteArray();
        }
    }

    @Nested
    class acquisition {

        @BeforeEach
        void setUp() throws IOException {
            doNothing().when(client).makeDirectory(any());
            doReturn(new Object()).when(client).copyFile(any(), any());
        }

        @DisplayName("acquisition : EDINETの書類取得APIでファイルをダウンロードする")
        @Test
        void acquisition_ok() throws InterruptedException, IOException {
            var storagePath = new File("path1");
            var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            server.enqueue(new MockResponse().setResponseCode(200));
            doReturn(null).when(client).copyFile(any(), any());

            assertDoesNotThrow(() -> client.acquisition(storagePath, parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents/docId?type=1&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );
        }

        @DisplayName("acquisition : EDINETの書類取得APIでエラーが発生したときの挙動を確認する")
        @ParameterizedTest
        @ValueSource(ints = {400, 404, 500, 503})
        void acquisition_FundanalyzerRestClientException(int httpStatus) throws InterruptedException, IOException {
            var storagePath = new File("path1");
            var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            server.enqueue(new MockResponse().setResponseCode(httpStatus));
            doReturn(null).when(client).copyFile(any(), any());

            var actual = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents/docId?type=1&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );

            System.out.println(actual.getMessage());
        }

        @Nested
        class circuitBreaker {

            private RestClient restClient;
            private CircuitBreakerRegistry circuitBreakerRegistry;
            private EdinetClient client;

            @BeforeEach
            void setUp() throws IOException {
                server = new MockWebServer();
                server.start();

                this.restClient = new AppConfig().restClientEdinet(properties());
                this.circuitBreakerRegistry = new CircuitBreakerRegistry.Builder()
                        .withCircuitBreakerConfig(
                                new CircuitBreakerConfig.Builder()
                                        .failureRateThreshold(100)
                                        .permittedNumberOfCallsInHalfOpenState(1)
                                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                                        .slidingWindowSize(2)
                                        .recordException(new EdinetClient.RecordFailurePredicate())
                                        .build()
                        )
                        .build();
                this.client = Mockito.spy(new EdinetClient(
                        restClient,
                        retryTemplate,
                        circuitBreakerRegistry,
                        rateLimiterRegistry
                ));
                this.client.subscriptionKey = "subscriptionKey";

                Mockito.clearInvocations(client);
                Mockito.reset(client);
            }

            @DisplayName("acquisition : HTTPステータス404のときにサーキットブレーカーがオープンすること")
            @Test
            void not_found() throws IOException {
                var storagePath = new File("path1");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                server.enqueue(new MockResponse().setResponseCode(404));
                server.enqueue(new MockResponse().setResponseCode(404));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("データが取得できません。パラメータの設定値を見直してください。対象の書類が非開示となっている可能性があります。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("acquisition : HTTPステータス500のときにサーキットブレーカーがオープンすること")
            @Test
            void internal_server_error() throws IOException {
                var storagePath = new File("path1");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                server.enqueue(new MockResponse().setResponseCode(500));
                server.enqueue(new MockResponse().setResponseCode(500));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("EDINET のトップページ又は金融庁ウェブサイトの各種情報検索サービスにてメンテナンス等の情報を確認してください。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("acquisition : HTTPステータス502のときにサーキットブレーカーがオープンすること")
            @Test
            void other_error() throws IOException {
                var storagePath = new File("path1");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                server.enqueue(new MockResponse().setResponseCode(502));
                server.enqueue(new MockResponse().setResponseCode(502));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("EDINET API仕様書に規定されていないHTTPステータスコードが返却されました。スタックトレースを参考に詳細を確認してください。"));
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("acquisition : 通信タイムアウトのときにサーキットブレーカーがオープンすること")
            @Test
            void timeout() throws IOException {
                var storagePath = new File("path1");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
                server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("IO系のエラーにより、HTTP通信に失敗しました。スタックトレースを参考に原因を特定してください。"));

                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertEquals("edinetとの通信でサーキットブレーカーがオープンしました。", actual2.getMessage());
                assertEquals("OPEN", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                assertEquals(2, server.getRequestCount());
            }

            @DisplayName("acquisition : サーキットブレーカーがオープンしないこと")
            @Test
            void bad_request() throws IOException {
                var storagePath = new File("path1");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                server.enqueue(new MockResponse().setResponseCode(400));
                server.enqueue(new MockResponse().setResponseCode(400));
                server.enqueue(new MockResponse().setResponseCode(400));
                server.enqueue(new MockResponse().setResponseCode(400));

                var actual1 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual1.getMessage()).contains("リクエスト内容が誤っています。リクエストの内容（エンドポイント、パラメータの形式等）を見直してください。"));
                assertEquals("CLOSED", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                var actual2 = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual2.getMessage()).contains("リクエスト内容が誤っています。リクエストの内容（エンドポイント、パラメータの形式等）を見直してください。"));
                assertEquals("CLOSED", circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getState().name());

                // オープンしないからリトライは4回
                assertEquals(4, server.getRequestCount());
            }
        }

        @Nested
        class rateLimiter {

            private RestClient restClient;
            private RateLimiterRegistry rateLimiterRegistry;
            private EdinetClient client;

            @DisplayName("acquisition : レートリミッターが作動すること")
            @Test
            void rateLimiter_do() throws IOException {
                restClient = new AppConfig().restClientEdinet(properties());
                rateLimiterRegistry = new RateLimiterRegistry.Builder()
                        .withRateLimiterConfig(
                                new RateLimiterConfig.Builder()
                                        .limitRefreshPeriod(Duration.ofMillis(10000))
                                        .limitForPeriod(1)
                                        .timeoutDuration(Duration.ofMillis(0))
                                        .build()
                        )
                        .build();
                client = Mockito.spy(new EdinetClient(
                        restClient,
                        retryTemplate,
                        circuitBreakerRegistry,
                        rateLimiterRegistry
                ));
                client.subscriptionKey = "subscriptionKey";

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                var storagePath = new File("path1");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(200));

                assertDoesNotThrow(() -> client.acquisition(storagePath, parameter));
                var actual = assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));
                assertTrue(Objects.requireNonNull(actual.getMessage()).contains("との通信でレートリミッターが作動しました。"));
                assertEquals("edinet", rateLimiterRegistry.rateLimiter("edinet").getName());

                assertEquals(1, server.getRequestCount());
            }

            @DisplayName("acquisition : レートリミッターが作動しないこと")
            @Test
            void rateLimiter_dont() throws IOException {
                restClient = new AppConfig().restClientEdinet(properties());
                rateLimiterRegistry = new RateLimiterRegistry.Builder()
                        .withRateLimiterConfig(
                                new RateLimiterConfig.Builder()
                                        .limitRefreshPeriod(Duration.ofMillis(10000))
                                        .limitForPeriod(10)
                                        .timeoutDuration(Duration.ofMillis(0))
                                        .build()
                        )
                        .build();
                client = Mockito.spy(new EdinetClient(
                        restClient,
                        retryTemplate,
                        circuitBreakerRegistry,
                        rateLimiterRegistry
                ));
                client.subscriptionKey = "subscriptionKey";

                doNothing().when(client).makeDirectory(any());
                doReturn(new Object()).when(client).copyFile(any(), any());

                var storagePath = new File("path");
                var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

                server.enqueue(new MockResponse().setResponseCode(200));
                server.enqueue(new MockResponse().setResponseCode(200));

                assertDoesNotThrow(() -> client.acquisition(storagePath, parameter));
                assertDoesNotThrow(() -> client.acquisition(storagePath, parameter));
                assertEquals(2, server.getRequestCount());
            }
        }

        @DisplayName("acquisition : 通信をリトライする")
        @Test
        void retryable() throws InterruptedException {
            var storagePath = new File("path1");
            var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

            assertThrows(FundanalyzerRestClientException.class, () -> client.acquisition(storagePath, parameter));

            var recordedRequest = server.takeRequest();
            assertAll("request",
                    () -> assertEquals("/api/v2/documents/docId?type=1&Subscription-Key=subscriptionKey", recordedRequest.getPath()),
                    () -> assertEquals("GET", recordedRequest.getMethod())
            );
            assertEquals(2, server.getRequestCount());
            assertEquals(2, circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getMetrics().getNumberOfFailedCalls());
        }
    }

    @Nested
    class redirectAndContent {

        @DisplayName("list : リダイレクトを追わず、クエリを除いた移転先を含めて失敗すること")
        @Test
        void list_redirect() {
            var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);
            for (int i = 0; i < 2; i++) {
                server.enqueue(new MockResponse().setResponseCode(301)
                        .setHeader("Location", server.url("/moved/documents.json?Subscription-Key=secret").toString())
                        .setBody("moved to ?Subscription-Key=secret"));
            }

            var actual = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));

            assertTrue(Objects.requireNonNull(actual.getMessage()).contains("移転先:" + server.url("/moved/documents.json")));
            assertFalse(actual.getMessage().contains("secret"));
            assertEquals(2, server.getRequestCount());
            assertEquals(2, circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getMetrics().getNumberOfFailedCalls());
        }

        @DisplayName("list : HTMLが返却されたときに失敗すること")
        @Test
        void list_html() {
            var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);
            for (int i = 0; i < 2; i++) {
                server.enqueue(new MockResponse().setResponseCode(200)
                        .setHeader("Content-Type", "text/html")
                        .setBody("<html>error</html>"));
            }

            assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
            assertEquals(2, circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getMetrics().getNumberOfFailedCalls());
        }

        @DisplayName("acquisition : リダイレクトを追わずに失敗すること")
        @Test
        void acquisition_redirect(@TempDir final Path storagePath) {
            var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);
            for (int i = 0; i < 2; i++) {
                server.enqueue(new MockResponse().setResponseCode(302)
                        .setHeader("Location", server.url("/moved?Subscription-Key=secret").toString()));
            }

            var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> client.acquisition(storagePath.toFile(), parameter));

            assertTrue(Objects.requireNonNull(actual.getMessage()).contains("移転先:" + server.url("/moved")));
            assertFalse(actual.getMessage().contains("secret"));
            assertEquals(2, server.getRequestCount());
            assertFalse(Files.exists(storagePath.resolve("docId.zip")));
        }

        @DisplayName("acquisition : zip以外の応答を保存せずに失敗すること")
        @Test
        void acquisition_not_zip(@TempDir final Path storagePath) {
            var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);
            for (int i = 0; i < 2; i++) {
                server.enqueue(new MockResponse().setResponseCode(200)
                        .setHeader("Content-Type", "application/octet-stream")
                        .setBody("<html>error</html>"));
            }

            var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> client.acquisition(storagePath.toFile(), parameter));

            assertTrue(Objects.requireNonNull(actual.getMessage()).contains("zip以外の応答"));
            assertTrue(actual.getMessage().contains("<html>error</html>"));
            assertFalse(Files.exists(storagePath.resolve("docId.zip")));
            assertEquals(2, circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_EDINET).getMetrics().getNumberOfFailedCalls());
        }

        @DisplayName("acquisition : zipの応答を保存すること")
        @Test
        void acquisition_zip(@TempDir final Path storagePath) throws IOException {
            var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);
            var body = new byte[]{'P', 'K', 3, 4, 1, 2, 3};
            server.enqueue(new MockResponse().setResponseCode(200).setBody(new okio.Buffer().write(body)));

            assertDoesNotThrow(() -> client.acquisition(storagePath.toFile(), parameter));

            assertArrayEquals(body, Files.readAllBytes(storagePath.resolve("docId.zip")));
        }
    }

    private static RestClientProperties properties() {
        var edinet = new RestClientProperties.Settings();
        edinet.setBaseUri(String.format("http://localhost:%s", server.getPort()));
        edinet.setConnectTimeout(Duration.ofMillis(100));
        edinet.setReadTimeout(Duration.ofMillis(100));
        edinet.setMaxAttempts(2);
        edinet.setBackOff(Duration.ofMillis(1));
        return new RestClientProperties(Map.of(
                "edinet", edinet
        ));
    }
}