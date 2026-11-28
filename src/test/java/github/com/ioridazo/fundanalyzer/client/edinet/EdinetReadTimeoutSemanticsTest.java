package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 読み取りタイムアウトの意味（受信が止まった時間で打ち切り、ダウンロード全体の時間では打ち切らない）を確かめる。
 */
@Timeout(30)
class EdinetReadTimeoutSemanticsTest {

    private static final Duration READ_TIMEOUT = Duration.ofMillis(300);

    private MockWebServer server;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private EdinetCodeListClient client() {
        final var settings = new RestClientProperties.Settings();
        settings.setBaseUri(server.url("/").toString().replaceAll("/$", ""));
        settings.setConnectTimeout(Duration.ofSeconds(2));
        settings.setReadTimeout(READ_TIMEOUT);
        settings.setMaxAttempts(1);
        settings.setBackOff(Duration.ofMillis(1));
        final var properties = new RestClientProperties(Map.of("edinet-codelist", settings));
        return new EdinetCodeListClient(
                new AppConfig().restClientEdinetCodeList(properties),
                new AppConfig().retryTemplateEdinetCodeList(properties),
                new CircuitBreakerRegistry.Builder().build(),
                new RateLimiterRegistry.Builder().build());
    }

    private static byte[] zipBody(final int length) {
        final byte[] body = new byte[length];
        Arrays.fill(body, (byte) 7);
        body[0] = 'P';
        body[1] = 'K';
        body[2] = 3;
        body[3] = 4;
        return body;
    }

    @Test
    void doesNotCutOffSlowButProgressingDownload(@TempDir final Path storagePath) throws IOException {
        // 全体で READ_TIMEOUT の 2 倍以上かかるが、受信が止まる時間は READ_TIMEOUT より短い
        final byte[] body = zipBody(4000);
        server.enqueue(new MockResponse().setResponseCode(200)
                .setBody(new okio.Buffer().write(body))
                .throttleBody(500, 100, TimeUnit.MILLISECONDS));

        final long start = System.nanoTime();
        client().download(storagePath.toFile());
        final long elapsedMillis = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertArrayEquals(body, Files.readAllBytes(storagePath.resolve("Edinetcode.zip")));
        assertTrue(elapsedMillis > READ_TIMEOUT.toMillis() * 2, "elapsed=" + elapsedMillis);
    }

    @Test
    void cutsOffWhenBodyStalls(@TempDir final Path storagePath) {
        // 応答ヘッダの後、本文が READ_TIMEOUT を超えて止まる
        server.enqueue(new MockResponse().setResponseCode(200)
                .setBody(new okio.Buffer().write(zipBody(100)))
                .setBodyDelay(3, TimeUnit.SECONDS));

        final long start = System.nanoTime();
        assertThrows(FundanalyzerRestClientException.class, () -> client().download(storagePath.toFile()));
        final long elapsedMillis = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertTrue(elapsedMillis < 2000, "elapsed=" + elapsedMillis);
        assertEquals(1, server.getRequestCount());
    }
}
