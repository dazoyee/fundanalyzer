package github.com.ioridazo.fundanalyzer.config;

import github.com.ioridazo.fundanalyzer.domain.domain.specification.StockCompanyStalenessSpecification;
import github.com.ioridazo.fundanalyzer.domain.interactor.ViewValuationInteractor;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerCircuitBreakerRecordException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRateLimiterException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerShortCircuitException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpHeaders;

import java.io.IOException;
import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppConfigTest {

    @Test
    @DisplayName("restClientJsoup は userAgent 設定があるとき default header に設定する")
    void restClientJsoup_setsUserAgentHeader() throws IOException, InterruptedException {
        final RestClientProperties.Settings jsoup = jsoupSettings();
        jsoup.setUserAgent("Mozilla/5.0 test");

        final var actual = new AppConfig().restClientJsoup(new RestClientProperties(Map.of("jsoup", jsoup)));
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "text/plain").setBody("ok"));
            server.start();

            assertEquals("ok", actual.get().uri(server.url("/test").toString()).retrieve().body(String.class));

            final RecordedRequest request = server.takeRequest();
            assertEquals("GET", request.getMethod());
            assertEquals("Mozilla/5.0 test", request.getHeader(HttpHeaders.USER_AGENT));
        }
    }

    @Test
    @DisplayName("retryTemplateJsoup はサーキットブレーカーとレートリミッターによる失敗を再試行しない")
    void retryTemplateJsoup_doesNotRetryWithoutCommunication() {
        final var actual = new AppConfig().retryTemplateJsoup(new RestClientProperties(Map.of("jsoup", retrySettings())));

        for (final RuntimeException exception : List.of(
                new FundanalyzerShortCircuitException("open"), new FundanalyzerRateLimiterException("limit"))) {
            final AtomicInteger count = new AtomicInteger();
            assertThrows(exception.getClass(), () -> actual.execute(context -> {
                count.incrementAndGet();
                throw exception;
            }));
            assertEquals(1, count.get());
        }
    }

    @Test
    @DisplayName("retryTemplateJsoup は通信に失敗した場合は再試行する")
    void retryTemplateJsoup_retriesOnCommunicationFailure() {
        final var actual = new AppConfig().retryTemplateJsoup(new RestClientProperties(Map.of("jsoup", retrySettings())));
        final AtomicInteger count = new AtomicInteger();

        assertThrows(FundanalyzerCircuitBreakerRecordException.class, () -> actual.execute(context -> {
            count.incrementAndGet();
            throw new FundanalyzerCircuitBreakerRecordException("403", null);
        }));
        assertEquals(2, count.get());
    }

    @Test
    @DisplayName("restClientJsoup は userAgent 設定が空のとき User-Agent を設定しない")
    void restClientJsoup_doesNotSetUserAgentHeaderWhenBlank() throws IOException, InterruptedException {
        final RestClientProperties.Settings jsoup = jsoupSettings();
        jsoup.setUserAgent(" ");

        final var actual = new AppConfig().restClientJsoup(new RestClientProperties(Map.of("jsoup", jsoup)));
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "text/plain").setBody("ok"));
            server.start();

            actual.get().uri(server.url("/test").toString()).retrieve().body(String.class);

            assertFalse(" ".equals(server.takeRequest().getHeader(HttpHeaders.USER_AGENT)));
        }
    }

    @Test
    @DisplayName("viewAllValuation は allValuationView キャッシュを使用する")
    void viewAllValuation_hasCacheableAnnotation() throws NoSuchMethodException {
        final Method method = ViewValuationInteractor.class.getMethod("viewAllValuation");
        final Cacheable cacheable = method.getAnnotation(Cacheable.class);

        assertNotNull(cacheable);
        assertEquals("allValuationView", cacheable.value()[0]);
    }

    @Test
    @DisplayName("findStaleCompanies は staleStockCompanies キャッシュを使用する")
    void findStaleCompanies_hasCacheableAnnotation() throws NoSuchMethodException {
        final Method method = StockCompanyStalenessSpecification.class.getMethod("findStaleCompanies");
        final Cacheable cacheable = method.getAnnotation(Cacheable.class);

        assertNotNull(cacheable);
        assertEquals("staleStockCompanies", cacheable.value()[0]);
    }

    private RestClientProperties.Settings retrySettings() {
        final RestClientProperties.Settings jsoup = jsoupSettings();
        jsoup.setMaxAttempts(2);
        jsoup.setBackOff(Duration.ofMillis(1));
        return jsoup;
    }

    private RestClientProperties.Settings jsoupSettings() {
        final RestClientProperties.Settings jsoup = new RestClientProperties.Settings();
        jsoup.setConnectTimeout(Duration.ofSeconds(1));
        jsoup.setReadTimeout(Duration.ofSeconds(1));
        jsoup.setMaxAttempts(1);
        jsoup.setBackOff(Duration.ZERO);
        return jsoup;
    }
}
