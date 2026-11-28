package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 接続先ごとの読み取りタイムアウトが、それぞれの設定値で効くことを確かめる。
 */
@Timeout(30)
class RestClientTimeoutTest {

    private MockWebServer server;
    private RestClient edinet;
    private RestClient codeList;
    private RestClient jsoup;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        final String baseUri = server.url("/").toString().replaceAll("/$", "");
        final var properties = new RestClientProperties(Map.of(
                "edinet", settings(baseUri, Duration.ofMillis(200)),
                "edinet-codelist", settings(baseUri, Duration.ofSeconds(3)),
                "jsoup", settings(null, Duration.ofMillis(200))));
        final var appConfig = new AppConfig();
        edinet = appConfig.restClientEdinet(properties);
        codeList = appConfig.restClientEdinetCodeList(properties);
        jsoup = appConfig.restClientJsoup(properties);
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private static RestClientProperties.Settings settings(final String baseUri, final Duration readTimeout) {
        final var settings = new RestClientProperties.Settings();
        settings.setBaseUri(baseUri);
        settings.setConnectTimeout(Duration.ofSeconds(2));
        settings.setReadTimeout(readTimeout);
        return settings;
    }

    private void enqueueDelayed() {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("ok").setHeadersDelay(800, TimeUnit.MILLISECONDS));
    }

    @Test
    void edinetUsesItsOwnReadTimeout() {
        enqueueDelayed();

        assertThrows(ResourceAccessException.class, () -> edinet.get().uri("/x").retrieve().body(String.class));
    }

    @Test
    void codeListUsesItsOwnReadTimeout() {
        enqueueDelayed();

        assertEquals("ok", codeList.get().uri("/x").retrieve().body(String.class));
    }

    @Test
    void jsoupUsesItsOwnReadTimeout() {
        enqueueDelayed();

        assertThrows(ResourceAccessException.class, () -> jsoup.get().uri(server.url("/x").toString()).retrieve().body(String.class));
    }
}
