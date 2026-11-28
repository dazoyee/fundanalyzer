package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.client.LogCapture;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionType;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListType;
import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.UnknownContentTypeException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EDINET への HTTP クライアントが投げる例外の型・サーキットブレーカーの失敗記録・試行回数を、
 * HTTP クライアント実装によらず保つための特性化テスト。
 * あわせて、API キーが例外・ログに出ないことを確かめる。
 */
@Timeout(30)
class EdinetFailureCharacterizationTest {

    private static final String API_KEY = "dummy-api-key-for-leak-check";
    private static final byte[] ZIP = {'P', 'K', 3, 4, 1, 2, 3};
    private static final String LIST_JSON = "{\"metadata\":{\"title\":\"t\",\"parameter\":{\"date\":\"2019-04-01\",\"type\":\"1\"},"
            + "\"resultset\":{\"count\":0},\"processDateTime\":\"2019-04-01 00:00\",\"status\":\"200\",\"message\":\"OK\"},\"results\":[]}";

    enum Scenario {
        OK, NOT_FOUND, UNAUTHORIZED, SERVER_ERROR, BAD_REQUEST, FORBIDDEN_BLOCKED, FORBIDDEN_OTHER,
        READ_TIMEOUT, NOT_JSON, NOT_ZIP, REDIRECT, CONNECTION_REFUSED
    }

    /**
     * @param messageContains   FundanalyzerRestClientException のメッセージに含まれる文字列。null は成功を表す
     * @param cause             原因の型
     * @param status            原因が HTTP エラー応答のときのステータス。それ以外は 0
     * @param failedCalls       サーキットブレーカーが失敗として記録した回数（試行回数と同じ）
     * @param requests          サーバが受け取ったリクエスト数
     */
    record Expect(String messageContains, Class<?> cause, int status, int failedCalls, int requests) {
        static Expect ok() {
            return new Expect(null, null, 0, 0, 1);
        }

        static Expect http(final String message, final int status, final int failedCalls) {
            return new Expect(message, RestClientResponseException.class, status, failedCalls, 2);
        }

        static Expect io(final int requests) {
            return new Expect("IO系のエラー", ResourceAccessException.class, 0, 2, requests);
        }
    }

    private MockWebServer server;
    private boolean serverShutdown;
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        serverShutdown = false;
    }

    @AfterEach
    void tearDown() throws IOException {
        if (!serverShutdown) {
            server.shutdown();
        }
    }

    private RestClientProperties properties(final String baseUri) {
        final Supplier<RestClientProperties.Settings> settings = () -> {
            final var s = new RestClientProperties.Settings();
            s.setBaseUri(baseUri);
            s.setConnectTimeout(Duration.ofMillis(100));
            s.setReadTimeout(Duration.ofMillis(100));
            s.setMaxAttempts(2);
            s.setBackOff(Duration.ofMillis(1));
            return s;
        };
        return new RestClientProperties(Map.of("edinet", settings.get(), "edinet-codelist", settings.get()));
    }

    private String baseUri() {
        return server.url("/").toString().replaceAll("/$", "");
    }

    private EdinetClient edinetClient(final String baseUri) {
        final var properties = properties(baseUri);
        circuitBreakerRegistry = new CircuitBreakerRegistry.Builder()
                .withCircuitBreakerConfig(CircuitBreakerConfig.custom()
                        .recordException(new EdinetClient.RecordFailurePredicate()).build())
                .build();
        final var client = new EdinetClient(
                new AppConfig().restClientEdinet(properties),
                new AppConfig().retryTemplateEdinet(properties),
                circuitBreakerRegistry,
                new RateLimiterRegistry.Builder().build());
        client.subscriptionKey = API_KEY;
        return client;
    }

    private EdinetCodeListClient codeListClient(final String baseUri) {
        final var properties = properties(baseUri);
        circuitBreakerRegistry = new CircuitBreakerRegistry.Builder()
                .withCircuitBreakerConfig(CircuitBreakerConfig.custom()
                        .recordException(new EdinetCodeListClient.RecordFailurePredicate()).build())
                .build();
        return new EdinetCodeListClient(
                new AppConfig().restClientEdinetCodeList(properties),
                new AppConfig().retryTemplateEdinetCodeList(properties),
                circuitBreakerRegistry,
                new RateLimiterRegistry.Builder().build());
    }

    private void enqueue(final Scenario scenario, final String body200) throws IOException {
        for (int i = 0; i < 2; i++) {
            switch (scenario) {
                case OK -> server.enqueue(new MockResponse().setResponseCode(200)
                        .setHeader("Content-Type", body200 == null ? "application/octet-stream" : "application/json")
                        .setBody(body200 == null ? new okio.Buffer().write(ZIP) : new okio.Buffer().writeUtf8(body200)));
                case NOT_FOUND -> server.enqueue(new MockResponse().setResponseCode(404));
                case UNAUTHORIZED -> server.enqueue(new MockResponse().setResponseCode(401));
                case SERVER_ERROR -> server.enqueue(new MockResponse().setResponseCode(500));
                case BAD_REQUEST -> server.enqueue(new MockResponse().setResponseCode(400));
                case FORBIDDEN_BLOCKED -> server.enqueue(new MockResponse().setResponseCode(403).setBody("The request is blocked."));
                case FORBIDDEN_OTHER -> server.enqueue(new MockResponse().setResponseCode(403).setBody("forbidden"));
                case READ_TIMEOUT -> server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
                case NOT_JSON -> server.enqueue(new MockResponse().setResponseCode(200)
                        .setHeader("Content-Type", "text/html").setBody("<html>error</html>"));
                case NOT_ZIP -> server.enqueue(new MockResponse().setResponseCode(200)
                        .setHeader("Content-Type", "text/html").setBody("<html>error</html>"));
                case REDIRECT -> server.enqueue(new MockResponse().setResponseCode(302)
                        .setHeader("Location", server.url("/moved?Subscription-Key=" + API_KEY).toString()));
                case CONNECTION_REFUSED -> {
                    if (!serverShutdown) {
                        server.shutdown();
                        serverShutdown = true;
                    }
                }
            }
        }
    }

    private void assertOutcome(final Expect expect, final Throwable thrown) {
        final CircuitBreaker breaker = circuitBreakerRegistry.getAllCircuitBreakers().iterator().next();
        assertEquals(expect.failedCalls(), breaker.getMetrics().getNumberOfFailedCalls());
        if (expect.messageContains() == null) {
            assertNull(thrown);
        } else {
            assertInstanceOf(FundanalyzerRestClientException.class, thrown);
            assertTrue(thrown.getMessage().contains(expect.messageContains()), thrown.getMessage());
            if (expect.cause() == null) {
                assertNull(thrown.getCause());
            } else {
                assertInstanceOf(expect.cause(), thrown.getCause());
            }
            if (thrown.getCause() instanceof RestClientResponseException e && expect.status() != 0) {
                assertEquals(expect.status(), e.getStatusCode().value());
            }
        }
        if (expect.requests() >= 0 && !serverShutdown) {
            assertEquals(expect.requests(), server.getRequestCount());
        }
    }

    private static Throwable run(final Runnable runnable) {
        try {
            runnable.run();
            return null;
        } catch (final Throwable t) {
            return t;
        }
    }

    @Nested
    class list {

        private Expect expect(final Scenario scenario) {
            return switch (scenario) {
                case OK -> Expect.ok();
                case NOT_FOUND -> Expect.http("データが取得できません", 404, 2);
                case UNAUTHORIZED -> Expect.http("規定されていないHTTPステータスコード", 401, 2);
                case SERVER_ERROR -> Expect.http("メンテナンス", 500, 2);
                case BAD_REQUEST -> Expect.http("リクエスト内容が誤っています", 400, 0);
                case FORBIDDEN_BLOCKED, FORBIDDEN_OTHER -> Expect.http("規定されていないHTTPステータスコード", 403, 2);
                case READ_TIMEOUT -> Expect.io(2);
                case NOT_JSON, NOT_ZIP -> new Expect("HttpMessageConverter", UnknownContentTypeException.class, 0, 2, 2);
                case REDIRECT -> Expect.http("リダイレクト", 302, 2);
                case CONNECTION_REFUSED -> Expect.io(0);
            };
        }

        @ParameterizedTest
        @EnumSource(value = Scenario.class, mode = EnumSource.Mode.EXCLUDE, names = {"NOT_ZIP", "FORBIDDEN_BLOCKED", "FORBIDDEN_OTHER"})
        void list_outcome(final Scenario scenario) throws IOException {
            final EdinetClient client = edinetClient(baseUri());
            enqueue(scenario, LIST_JSON);
            final var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            final Throwable thrown = run(() -> assertNotNull(client.list(parameter)));

            assertOutcome(expect(scenario), thrown);
        }
    }

    @Nested
    class acquisition {

        private Expect expect(final Scenario scenario) {
            return switch (scenario) {
                case OK -> Expect.ok();
                case NOT_FOUND -> Expect.http("データが取得できません", 404, 2);
                case UNAUTHORIZED -> Expect.http("規定されていないHTTPステータスコード", 401, 2);
                case SERVER_ERROR -> Expect.http("メンテナンス", 500, 2);
                case BAD_REQUEST -> Expect.http("リクエスト内容が誤っています", 400, 0);
                case FORBIDDEN_BLOCKED -> Expect.http("ブロックされました", 403, 2);
                case FORBIDDEN_OTHER -> Expect.http("規定されていないHTTPステータスコード", 403, 2);
                case READ_TIMEOUT -> Expect.io(2);
                case NOT_ZIP, NOT_JSON -> new Expect("zip以外の応答", null, 0, 2, 2);
                case REDIRECT -> Expect.http("リダイレクト", 302, 2);
                case CONNECTION_REFUSED -> Expect.io(0);
            };
        }

        @ParameterizedTest
        @EnumSource(value = Scenario.class, mode = EnumSource.Mode.EXCLUDE, names = {"NOT_JSON"})
        void acquisition_outcome(final Scenario scenario, @TempDir final Path storagePath) throws IOException {
            final EdinetClient client = edinetClient(baseUri());
            enqueue(scenario, null);
            final var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            // 2 回目の試行で同名ファイルが既にあると結果が変わるため、1 回目で成功する OK は 1 回だけ受ける
            final Throwable thrown = run(() -> client.acquisition(storagePath.toFile(), parameter));

            assertOutcome(scenario == Scenario.OK ? new Expect(null, null, 0, 0, 1) : expect(scenario), thrown);
            assertEquals(scenario == Scenario.OK, Files.exists(storagePath.resolve("docId.zip")));
        }
    }

    @Nested
    class codeList {

        private Expect expect(final Scenario scenario) {
            return switch (scenario) {
                case OK -> Expect.ok();
                case NOT_FOUND, UNAUTHORIZED, SERVER_ERROR, BAD_REQUEST, FORBIDDEN_BLOCKED, FORBIDDEN_OTHER ->
                        new Expect("EDINETコードリストを取得できませんでした", RestClientResponseException.class,
                                switch (scenario) {
                                    case NOT_FOUND -> 404;
                                    case UNAUTHORIZED -> 401;
                                    case SERVER_ERROR -> 500;
                                    case BAD_REQUEST -> 400;
                                    default -> 403;
                                }, 2, 2);
                case READ_TIMEOUT -> Expect.io(2);
                case NOT_ZIP, NOT_JSON -> new Expect("zip以外の応答", null, 0, 2, 2);
                case REDIRECT -> Expect.http("リダイレクト", 302, 2);
                case CONNECTION_REFUSED -> Expect.io(0);
            };
        }

        @ParameterizedTest
        @EnumSource(value = Scenario.class, mode = EnumSource.Mode.EXCLUDE, names = {"NOT_JSON"})
        void download_outcome(final Scenario scenario, @TempDir final Path storagePath) throws IOException {
            final EdinetCodeListClient client = codeListClient(baseUri());
            enqueue(scenario, null);

            final Throwable thrown = run(() -> client.download(storagePath.toFile()));

            assertOutcome(scenario == Scenario.OK ? new Expect(null, null, 0, 0, 1) : expect(scenario), thrown);
            assertEquals(scenario == Scenario.OK, Files.exists(storagePath.resolve("Edinetcode.zip")));
        }
    }

    @Nested
    class apiKeyLeak {

        @ParameterizedTest
        @EnumSource(value = Scenario.class, names = {"CONNECTION_REFUSED", "READ_TIMEOUT", "REDIRECT", "NOT_FOUND", "SERVER_ERROR", "UNAUTHORIZED"})
        void list_doesNotExposeApiKey(final Scenario scenario) throws IOException {
            final EdinetClient client = edinetClient(baseUri());
            enqueue(scenario, LIST_JSON);
            final var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            try (LogCapture logs = new LogCapture()) {
                final Throwable thrown = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertFalse(LogCapture.describe(thrown).contains(API_KEY), LogCapture.describe(thrown));
                assertFalse(logs.text().contains(API_KEY), logs.text());
            }
        }

        @ParameterizedTest
        @EnumSource(value = Scenario.class, names = {"CONNECTION_REFUSED", "READ_TIMEOUT", "REDIRECT", "NOT_FOUND", "SERVER_ERROR", "UNAUTHORIZED"})
        void acquisition_doesNotExposeApiKey(final Scenario scenario, @TempDir final Path storagePath) throws IOException {
            final EdinetClient client = edinetClient(baseUri());
            enqueue(scenario, null);
            final var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            try (LogCapture logs = new LogCapture()) {
                final Throwable thrown = assertThrows(FundanalyzerRestClientException.class,
                        () -> client.acquisition(storagePath.toFile(), parameter));
                assertFalse(LogCapture.describe(thrown).contains(API_KEY), LogCapture.describe(thrown));
                assertFalse(logs.text().contains(API_KEY), logs.text());
            }
        }

        /**
         * DEBUG ログにも API キーが出ない。ただし Apache HttpClient（org.apache.hc）は DEBUG でリクエスト URL を
         * 出力するため対象から外し、本番のログ設定でそのロガーを抑えていること（Log4j2ConfigTest）で守る。
         */
        @ParameterizedTest
        @EnumSource(value = Scenario.class, names = {"OK", "CONNECTION_REFUSED", "READ_TIMEOUT", "REDIRECT", "NOT_FOUND"})
        void list_doesNotExposeApiKeyInDebugLogs(final Scenario scenario) throws IOException {
            final EdinetClient client = edinetClient(baseUri());
            enqueue(scenario, LIST_JSON);
            final var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            try (LogCapture logs = new LogCapture(org.apache.logging.log4j.Level.DEBUG, "org.apache.hc")) {
                run(() -> client.list(parameter));
                assertFalse(logs.text().contains(API_KEY), logs.text());
            }
        }

        @ParameterizedTest
        @EnumSource(value = Scenario.class, names = {"OK", "CONNECTION_REFUSED", "READ_TIMEOUT", "REDIRECT", "NOT_FOUND"})
        void acquisition_doesNotExposeApiKeyInDebugLogs(final Scenario scenario, @TempDir final Path storagePath) throws IOException {
            final EdinetClient client = edinetClient(baseUri());
            enqueue(scenario, null);
            final var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            try (LogCapture logs = new LogCapture(org.apache.logging.log4j.Level.DEBUG, "org.apache.hc")) {
                run(() -> client.acquisition(storagePath.toFile(), parameter));
                assertFalse(logs.text().contains(API_KEY), logs.text());
            }
        }

        /**
         * 接続先に到達できない場合（接続タイムアウトまたはネットワーク到達不能）。
         */
        @org.junit.jupiter.api.Test
        void list_connectTimeout_doesNotExposeApiKey() {
            final EdinetClient client = edinetClient("http://10.255.255.1:81");
            final var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

            try (LogCapture logs = new LogCapture()) {
                final Throwable thrown = assertThrows(FundanalyzerRestClientException.class, () -> client.list(parameter));
                assertFalse(LogCapture.describe(thrown).contains(API_KEY), LogCapture.describe(thrown));
                assertFalse(logs.text().contains(API_KEY), logs.text());
            }
        }

        @org.junit.jupiter.api.Test
        void acquisition_connectTimeout_doesNotExposeApiKey(@TempDir final Path storagePath) {
            final EdinetClient client = edinetClient("http://10.255.255.1:81");
            final var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

            try (LogCapture logs = new LogCapture()) {
                final Throwable thrown = assertThrows(FundanalyzerRestClientException.class,
                        () -> client.acquisition(storagePath.toFile(), parameter));
                assertFalse(LogCapture.describe(thrown).contains(API_KEY), LogCapture.describe(thrown));
                assertFalse(logs.text().contains(API_KEY), logs.text());
            }
        }
    }
}
