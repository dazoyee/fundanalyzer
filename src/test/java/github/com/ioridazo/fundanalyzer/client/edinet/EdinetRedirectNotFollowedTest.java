package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.client.LogCapture;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionType;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListType;
import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EDINET への通信が、どのリダイレクト応答も追従せず失敗にし、
 * 例外・ログに生の移転先・本文・API キーを残さないことを確かめる。
 */
@Timeout(30)
class EdinetRedirectNotFollowedTest {

    private static final String API_KEY = "dummy-api-key-for-leak-check";
    private static final String BODY_MARKER = "redirect-body-marker";
    private static final int ATTEMPTS = 2;

    private MockWebServer server;
    private EdinetClient edinetClient;
    private EdinetCodeListClient codeListClient;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        final var edinet = settings();
        final var codeList = settings();
        final var properties = new RestClientProperties(Map.of("edinet", edinet, "edinet-codelist", codeList));
        final var appConfig = new AppConfig();
        edinetClient = new EdinetClient(
                appConfig.restClientEdinet(properties),
                appConfig.retryTemplateEdinet(properties),
                new CircuitBreakerRegistry.Builder().build(),
                new RateLimiterRegistry.Builder().build());
        edinetClient.subscriptionKey = API_KEY;
        codeListClient = new EdinetCodeListClient(
                appConfig.restClientEdinetCodeList(properties),
                appConfig.retryTemplateEdinetCodeList(properties),
                new CircuitBreakerRegistry.Builder().build(),
                new RateLimiterRegistry.Builder().build());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private RestClientProperties.Settings settings() {
        final var settings = new RestClientProperties.Settings();
        settings.setBaseUri(server.url("/").toString().replaceAll("/$", ""));
        settings.setConnectTimeout(Duration.ofSeconds(2));
        settings.setReadTimeout(Duration.ofSeconds(2));
        settings.setMaxAttempts(ATTEMPTS);
        settings.setBackOff(Duration.ofMillis(1));
        return settings;
    }

    /**
     * 追従された場合に取りこぼさないよう、試行回数より多くのリダイレクト応答を積む。
     */
    private void enqueueRedirects(final int status) {
        for (int i = 0; i < ATTEMPTS * 3; i++) {
            server.enqueue(new MockResponse().setResponseCode(status)
                    .setHeader("Location", server.url("/moved/path?Subscription-Key=" + API_KEY + "#fragment").toString())
                    .setBody(BODY_MARKER + " Subscription-Key=" + API_KEY));
        }
    }

    private void assertNotFollowed(final int status, final FundanalyzerRestClientException actual, final String originalPath)
            throws InterruptedException {
        assertEquals(ATTEMPTS, server.getRequestCount());
        for (int i = 0; i < ATTEMPTS; i++) {
            final RecordedRequest request = server.takeRequest();
            assertTrue(request.getPath().startsWith(originalPath), request.getPath());
        }
        assertTrue(actual.getMessage().contains("HTTPステータスコード:" + status), actual.getMessage());
        assertTrue(actual.getMessage().contains("移転先:" + server.url("/moved/path")), actual.getMessage());
        assertNoSecrets(actual);
        final var cause = assertInstanceOf(RestClientResponseException.class, actual.getCause());
        assertEquals(status, cause.getStatusCode().value());
        assertNoSecrets(cause);
        assertEquals("", cause.getResponseBodyAsString());
        assertFalse(String.valueOf(cause.getResponseHeaders()).contains("Subscription-Key"));
    }

    private static void assertNoSecrets(final Throwable throwable) {
        final String described = LogCapture.describe(throwable);
        assertFalse(described.contains(API_KEY), described);
        assertFalse(described.contains(BODY_MARKER), described);
        assertFalse(described.contains("fragment"), described);
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 302, 303, 307, 308})
    void list_doesNotFollowRedirect(final int status) throws InterruptedException {
        enqueueRedirects(status);
        final var parameter = new ListRequestParameter(LocalDate.parse("2019-04-01"), ListType.DEFAULT);

        try (LogCapture logs = new LogCapture()) {
            final var actual = assertThrows(FundanalyzerRestClientException.class, () -> edinetClient.list(parameter));

            assertNotFollowed(status, actual, "/api/v2/documents.json");
            assertFalse(logs.text().contains(API_KEY), logs.text());
            assertFalse(logs.text().contains(BODY_MARKER), logs.text());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 302, 303, 307, 308})
    void acquisition_doesNotFollowRedirect(final int status, @TempDir final Path storagePath) throws InterruptedException {
        enqueueRedirects(status);
        final var parameter = new AcquisitionRequestParameter("docId", AcquisitionType.DEFAULT);

        try (LogCapture logs = new LogCapture()) {
            final var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> edinetClient.acquisition(storagePath.toFile(), parameter));

            assertNotFollowed(status, actual, "/api/v2/documents/docId");
            assertFalse(Files.exists(storagePath.resolve("docId.zip")));
            assertFalse(logs.text().contains(API_KEY), logs.text());
            assertFalse(logs.text().contains(BODY_MARKER), logs.text());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 302, 303, 307, 308})
    void codeList_doesNotFollowRedirect(final int status, @TempDir final Path storagePath) throws InterruptedException {
        enqueueRedirects(status);

        try (LogCapture logs = new LogCapture()) {
            final var actual = assertThrows(FundanalyzerRestClientException.class,
                    () -> codeListClient.download(storagePath.toFile()));

            assertNotFollowed(status, actual, "/searchdocument/codelist/Edinetcode.zip");
            assertFalse(Files.exists(storagePath.resolve("Edinetcode.zip")));
            assertFalse(logs.text().contains(API_KEY), logs.text());
            assertFalse(logs.text().contains(BODY_MARKER), logs.text());
        }
    }
}
