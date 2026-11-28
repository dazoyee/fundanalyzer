package github.com.ioridazo.fundanalyzer.client.jsoup;

import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerCircuitBreakerRecordException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRateLimiterException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerScrapingException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerShortCircuitException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * スクレイピング用の HTTP クライアントが投げる例外の型・サーキットブレーカーの失敗記録・試行回数・
 * 再試行の対象外を、HTTP クライアント実装によらず保つための特性化テスト。
 */
@Timeout(30)
class JsoupFailureCharacterizationTest {

    private static final String USER_AGENT = "characterization-agent/1.0";
    private static final String TARGET = "nikkei";

    private MockWebServer server;
    private boolean serverShutdown;
    private CircuitBreakerRegistry circuitBreakerRegistry;
    private RateLimiterRegistry rateLimiterRegistry;
    private RestClientProperties properties;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        serverShutdown = false;
        final var jsoup = new RestClientProperties.Settings();
        jsoup.setConnectTimeout(Duration.ofMillis(100));
        jsoup.setReadTimeout(Duration.ofMillis(100));
        jsoup.setMaxAttempts(2);
        jsoup.setBackOff(Duration.ofMillis(1));
        jsoup.setUserAgent(USER_AGENT);
        properties = new RestClientProperties(Map.of("jsoup", jsoup));
        circuitBreakerRegistry = new CircuitBreakerRegistry.Builder()
                .withCircuitBreakerConfig(CircuitBreakerConfig.custom()
                        .recordException(new JsoupClient.RecordFailurePredicate()).build())
                .build();
        rateLimiterRegistry = new RateLimiterRegistry.Builder().build();
    }

    @AfterEach
    void tearDown() throws IOException {
        if (!serverShutdown) {
            server.shutdown();
        }
    }

    private JsoupClient client() {
        return new JsoupClient(
                properties,
                new AppConfig().restClientJsoup(properties),
                new AppConfig().retryTemplateJsoup(properties),
                circuitBreakerRegistry,
                rateLimiterRegistry);
    }

    private String url(final String path) {
        return server.url(path).toString();
    }

    private int failedCalls() {
        return circuitBreakerRegistry.circuitBreaker(TARGET).getMetrics().getNumberOfFailedCalls();
    }

    @Test
    void ok() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody("<html><body>ok</body></html>"));

        final Document actual = client().getForHtml(TARGET, "9999", url("/page"));

        assertEquals("ok", actual.body().text());
        assertEquals(1, server.getRequestCount());
        assertEquals(0, failedCalls());
        assertEquals(USER_AGENT, server.takeRequest().getHeader("User-Agent"));
    }

    @Test
    void notHtmlContentTypeIsReadAsText() {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/octet-stream").setBody("plain"));

        final Document actual = client().getForHtml(TARGET, "9999", url("/page"));

        assertEquals("plain", actual.body().text());
        assertEquals(0, failedCalls());
    }

    @Test
    void emptyBodyIsScrapingFailure() {
        server.enqueue(new MockResponse().setResponseCode(200));
        server.enqueue(new MockResponse().setResponseCode(200));

        final var client = client();
        final var actual = assertThrows(FundanalyzerScrapingException.class, () -> client.getForHtml(TARGET, "9999", url("/page")));

        assertInstanceOf(NullPointerException.class, actual.getCause());
        assertEquals(2, server.getRequestCount());
        assertEquals(0, failedCalls());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {400, 401, 404, 500, 503})
    void httpErrorIsRecordedFailure(final int status) {
        server.enqueue(new MockResponse().setResponseCode(status));
        server.enqueue(new MockResponse().setResponseCode(status));

        final var client = client();
        final var actual = assertThrows(FundanalyzerCircuitBreakerRecordException.class,
                () -> client.getForHtml(TARGET, "9999", url("/page")));

        assertTrue(actual.getMessage().contains("から200以外のHTTPステータスコードが返却されました。"));
        final var cause = assertInstanceOf(RestClientResponseException.class, actual.getCause());
        assertEquals(status, cause.getStatusCode().value());
        assertEquals(2, server.getRequestCount());
        assertEquals(2, failedCalls());
    }

    @Test
    void readTimeoutIsRecordedFailure() {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

        final var client = client();
        final var actual = assertThrows(FundanalyzerCircuitBreakerRecordException.class,
                () -> client.getForHtml(TARGET, "9999", url("/page")));

        assertTrue(actual.getMessage().contains("タイムアウトエラーが発生しました。"));
        assertInstanceOf(ResourceAccessException.class, actual.getCause());
        assertEquals(2, server.getRequestCount());
        assertEquals(2, failedCalls());
    }

    @Test
    void connectionRefusedIsRecordedFailure() throws IOException {
        final String url = url("/page");
        server.shutdown();
        serverShutdown = true;

        final var client = client();
        final var actual = assertThrows(FundanalyzerCircuitBreakerRecordException.class,
                () -> client.getForHtml(TARGET, "9999", url));

        assertTrue(actual.getMessage().contains("タイムアウトエラーが発生しました。"));
        assertInstanceOf(ResourceAccessException.class, actual.getCause());
        assertEquals(2, failedCalls());
    }

    @Test
    void followsRedirectAndKeepsUserAgent() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", url("/moved")));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody("<html><body>moved</body></html>"));

        final Document actual = client().getForHtml(TARGET, "9999", url("/page"));

        assertEquals("moved", actual.body().text());
        assertEquals(2, server.getRequestCount());
        final RecordedRequest first = server.takeRequest();
        final RecordedRequest second = server.takeRequest();
        assertEquals("/page", first.getPath());
        assertEquals("/moved", second.getPath());
        assertEquals(USER_AGENT, first.getHeader("User-Agent"));
        assertEquals(USER_AGENT, second.getHeader("User-Agent"));
        assertEquals(0, failedCalls());
    }

    @Test
    void openCircuitBreakerIsNotRetried() {
        circuitBreakerRegistry = new CircuitBreakerRegistry.Builder()
                .withCircuitBreakerConfig(CircuitBreakerConfig.custom()
                        .failureRateThreshold(100)
                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(2)
                        .recordException(new JsoupClient.RecordFailurePredicate()).build())
                .build();
        server.enqueue(new MockResponse().setResponseCode(404));
        server.enqueue(new MockResponse().setResponseCode(404));
        final var client = client();
        assertThrows(FundanalyzerCircuitBreakerRecordException.class, () -> client.getForHtml(TARGET, "9999", url("/page")));
        assertEquals(2, server.getRequestCount());

        assertThrows(FundanalyzerShortCircuitException.class, () -> client.getForHtml(TARGET, "9999", url("/page")));

        assertEquals(2, server.getRequestCount());
    }

    @Test
    void rateLimitIsNotRetried() {
        rateLimiterRegistry = new RateLimiterRegistry.Builder()
                .withRateLimiterConfig(RateLimiterConfig.custom()
                        .limitRefreshPeriod(Duration.ofSeconds(10))
                        .limitForPeriod(1)
                        .timeoutDuration(Duration.ZERO)
                        .build())
                .build();
        server.enqueue(new MockResponse().setResponseCode(200).setBody("<html><body>ok</body></html>"));
        final var client = client();
        client.getForHtml(TARGET, "9999", url("/page"));

        assertThrows(FundanalyzerRateLimiterException.class, () -> client.getForHtml(TARGET, "9999", url("/page")));

        assertEquals(1, server.getRequestCount());
    }
}
