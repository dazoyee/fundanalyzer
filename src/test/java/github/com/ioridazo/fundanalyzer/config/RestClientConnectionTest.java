package github.com.ioridazo.fundanalyzer.config;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HTTP クライアントの接続まわりの挙動を確かめる。
 * プロキシは JVM の設定に従い、Cookie はリクエスト間で持ち越さない。
 */
@Timeout(30)
class RestClientConnectionTest {

    private MockWebServer server;
    private ProxySelector originalProxySelector;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        originalProxySelector = ProxySelector.getDefault();
    }

    @AfterEach
    void tearDown() throws IOException {
        ProxySelector.setDefault(originalProxySelector);
        server.shutdown();
    }

    private static RestClientProperties properties(final String edinetBaseUri) {
        return new RestClientProperties(Map.of(
                "edinet", settings(edinetBaseUri),
                "edinet-codelist", settings(edinetBaseUri),
                "jsoup", settings(null)));
    }

    private static RestClientProperties.Settings settings(final String baseUri) {
        final var settings = new RestClientProperties.Settings();
        settings.setBaseUri(baseUri);
        settings.setConnectTimeout(Duration.ofSeconds(2));
        settings.setReadTimeout(Duration.ofSeconds(3));
        return settings;
    }

    private String serverBaseUri() {
        return server.url("/").toString().replaceAll("/$", "");
    }

    @Test
    void edinetDoesNotCarryCookiesBetweenRequests() throws InterruptedException {
        server.enqueue(new MockResponse().setBody("first").addHeader("Set-Cookie", "session=abc; Path=/"));
        server.enqueue(new MockResponse().setBody("second"));
        final RestClient edinet = new AppConfig().restClientEdinet(properties(serverBaseUri()));

        edinet.get().uri("/a").retrieve().body(String.class);
        edinet.get().uri("/b").retrieve().body(String.class);

        server.takeRequest();
        final RecordedRequest second = server.takeRequest();
        assertNull(second.getHeader("Cookie"));
    }

    @Test
    void jsoupDoesNotCarryCookiesBetweenRequests() throws InterruptedException {
        server.enqueue(new MockResponse().setBody("first").addHeader("Set-Cookie", "session=abc; Path=/"));
        server.enqueue(new MockResponse().setBody("second"));
        final RestClient jsoup = new AppConfig().restClientJsoup(properties(serverBaseUri()));

        jsoup.get().uri(serverBaseUri() + "/a").retrieve().body(String.class);
        jsoup.get().uri(serverBaseUri() + "/b").retrieve().body(String.class);

        server.takeRequest();
        final RecordedRequest second = server.takeRequest();
        assertNull(second.getHeader("Cookie"));
    }

    @Test
    void edinetFollowsJvmProxySettings() throws InterruptedException {
        // 既定の ProxySelector がプロキシを返すとき、リクエストはプロキシへ送られる
        ProxySelector.setDefault(new FixedProxySelector(new InetSocketAddress(server.getHostName(), server.getPort())));
        server.enqueue(new MockResponse().setBody("via-proxy"));
        final RestClient edinet = new AppConfig().restClientEdinet(properties("http://edinet.invalid"));

        final String body = edinet.get().uri("/documents.json").retrieve().body(String.class);

        assertEquals("via-proxy", body);
        final RecordedRequest request = server.takeRequest();
        // プロキシ宛てのリクエスト行は絶対 URI になる
        assertTrue(request.getRequestLine().startsWith("GET http://edinet.invalid/documents.json "),
                request.getRequestLine());
    }

    @Test
    void edinetConnectsDirectlyWithoutProxySettings() throws InterruptedException {
        server.enqueue(new MockResponse().setBody("direct"));
        final RestClient edinet = new AppConfig().restClientEdinet(properties(serverBaseUri()));

        final String body = edinet.get().uri("/documents.json").retrieve().body(String.class);

        assertEquals("direct", body);
        assertTrue(server.takeRequest().getRequestLine().startsWith("GET /documents.json "));
    }

    private static final class FixedProxySelector extends ProxySelector {

        private final InetSocketAddress address;

        private FixedProxySelector(final InetSocketAddress address) {
            this.address = address;
        }

        @Override
        public List<Proxy> select(final URI uri) {
            return List.of(new Proxy(Proxy.Type.HTTP, address));
        }

        @Override
        public void connectFailed(final URI uri, final SocketAddress sa, final IOException ioe) {
            // 何もしない
        }
    }
}
