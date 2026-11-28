package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.config.AppConfig;
import github.com.ioridazo.fundanalyzer.config.RestClientProperties;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(10)
class EdinetResponseErrorHandlerTest {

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

    @Nested
    class sanitizeLocation {

        @Test
        void removesQueryAndFragmentFromAbsoluteUrl() {
            final String actual = EdinetResponseErrorHandler.sanitizeLocation(
                    "https://user:password@example.com:8443/path?Subscription-Key=secret#fragment");

            assertEquals("https://example.com:8443/path", actual);
            assertFalse(actual.contains("secret"));
        }

        @Test
        void returnsRelativePath() {
            assertEquals("/redirect/path", EdinetResponseErrorHandler.sanitizeLocation("/redirect/path?key=secret#part"));
        }

        @Test
        void returnsNoneForNull() {
            assertEquals("(none)", EdinetResponseErrorHandler.sanitizeLocation(null));
        }
    }

    @Nested
    class request {

        @Test
        void treatsRedirectAsErrorWithoutFollowingIt() {
            server.enqueue(new MockResponse()
                    .setResponseCode(301)
                    .addHeader("Location", "/destination?Subscription-Key=secret"));
            final RestClient restClient = createRestClient();

            final RestClientResponseException exception = assertThrows(
                    RestClientResponseException.class,
                    () -> restClient.get().uri("/source").retrieve().body(String.class));

            assertEquals(301, exception.getStatusCode().value());
            assertEquals(1, server.getRequestCount());
            assertTrue(exception.getMessage().contains("location=/destination"));
            assertFalse(exception.getMessage().contains("secret"));
        }

        @Test
        void returnsSuccessfulResponse() {
            server.enqueue(new MockResponse().setResponseCode(200).setBody("ok"));
            final RestClient restClient = createRestClient();

            assertEquals("ok", restClient.get().uri("/source").retrieve().body(String.class));
            assertEquals(1, server.getRequestCount());
        }
    }

    /**
     * 本番と同じ生成方法の RestClient を、モックサーバを接続先にして作る。
     */
    private RestClient createRestClient() {
        final RestClientProperties.Settings settings = new RestClientProperties.Settings();
        settings.setBaseUri(server.url("/").toString());
        settings.setConnectTimeout(Duration.ofSeconds(2));
        settings.setReadTimeout(Duration.ofSeconds(2));
        return new AppConfig().restClientEdinet(new RestClientProperties(Map.of("edinet", settings)));
    }
}
