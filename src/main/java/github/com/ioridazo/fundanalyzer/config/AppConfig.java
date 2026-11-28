package github.com.ioridazo.fundanalyzer.config;

import github.com.ioridazo.fundanalyzer.client.edinet.EdinetResponseErrorHandler;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRateLimiterException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerShortCircuitException;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.aop.ObservedAspect;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.retry.support.RetryTemplateBuilder;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.DefaultUriBuilderFactory;

import java.util.List;
import java.util.concurrent.Executor;

@EnableAsync
@Configuration
public class AppConfig {

    private static final String EDINET = "edinet";
    private static final String EDINET_CODE_LIST = "edinet-codelist";
    private static final String JSOUP = "jsoup";

    @Bean("restEdinet")
    public RestClient restClientEdinet(final RestClientProperties properties) {
        return edinetRestClient(properties.getRestClient().get(EDINET));
    }

    @Bean("restEdinetCodeList")
    public RestClient restClientEdinetCodeList(final RestClientProperties properties) {
        return edinetRestClient(properties.getRestClient().get(EDINET_CODE_LIST));
    }

    @Bean("restJsoup")
    public RestClient restClientJsoup(final RestClientProperties properties) {
        final RestClientProperties.Settings settings = properties.getRestClient().get(JSOUP);
        // 組み立て済みの URL をそのまま渡すため、URI 変数の展開後にエンコードする方式にする
        final DefaultUriBuilderFactory uriBuilderFactory = new DefaultUriBuilderFactory();
        uriBuilderFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.URI_COMPONENT);
        final RestClient.Builder builder = RestClient.builder()
                .requestFactory(requestFactory(settings, true))
                .uriBuilderFactory(uriBuilderFactory);
        if (StringUtils.hasText(settings.getUserAgent())) {
            builder.defaultHeader(HttpHeaders.USER_AGENT, settings.getUserAgent());
        }
        return builder.build();
    }

    /**
     * EDINET 向けの RestClient。リダイレクトは追従せず、3xx を失敗にする。
     *
     * @param settings 接続先の設定
     * @return RestClient
     */
    private static RestClient edinetRestClient(final RestClientProperties.Settings settings) {
        return RestClient.builder()
                .baseUrl(settings.getBaseUri())
                .requestFactory(requestFactory(settings, false))
                .defaultStatusHandler(
                        HttpStatusCode::is3xxRedirection,
                        EdinetResponseErrorHandler::handleRedirect)
                .build();
    }

    /**
     * Apache HttpClient 5 によるリクエストファクトリ。
     * 接続タイムアウトは接続の確立、読み取りタイムアウトは
     * ソケットの無通信時間（本文の受信中も含む）に適用する。
     * 接続プールは接続先ごとに別のインスタンスにする。
     *
     * @param settings        接続先の設定
     * @param followRedirects リダイレクトに追従するか
     * @return リクエストファクトリ
     */
    private static ClientHttpRequestFactory requestFactory(
            final RestClientProperties.Settings settings, final boolean followRedirects) {
        final ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.of(settings.getConnectTimeout()))
                .setSocketTimeout(Timeout.of(settings.getReadTimeout()))
                .build();
        final HttpClientBuilder builder = HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(connectionConfig)
                        .build());
        // 再試行は RetryTemplate が担うため、自動再試行は無効にする
        builder.disableAutomaticRetries();
        if (!followRedirects) {
            builder.disableRedirectHandling();
        }
        return new HttpComponentsClientHttpRequestFactory(builder.build());
    }

    @Bean("retryEdinet")
    public RetryTemplate retryTemplateEdinet(final RestClientProperties properties) {
        final RestClientProperties.Settings settings = properties.getRestClient().get(EDINET);
        return new RetryTemplateBuilder()
                .maxAttempts(settings.getMaxAttempts())
                .fixedBackoff(settings.getBackOff().toMillis())
                .build();
    }

    @Bean("retryEdinetCodeList")
    public RetryTemplate retryTemplateEdinetCodeList(final RestClientProperties properties) {
        final RestClientProperties.Settings settings = properties.getRestClient().get(EDINET_CODE_LIST);
        return new RetryTemplateBuilder()
                .maxAttempts(settings.getMaxAttempts())
                .fixedBackoff(settings.getBackOff().toMillis())
                .build();
    }

    @Bean("retryJsoup")
    public RetryTemplate retryTemplateJsoup(final RestClientProperties properties) {
        final RestClientProperties.Settings settings = properties.getRestClient().get(JSOUP);
        // サーキットブレーカーやレートリミッターで通信せずに失敗した場合は、待って再試行しても結果が変わらない
        return new RetryTemplateBuilder()
                .maxAttempts(settings.getMaxAttempts())
                .fixedBackoff(settings.getBackOff().toMillis())
                .notRetryOn(List.of(FundanalyzerShortCircuitException.class, FundanalyzerRateLimiterException.class))
                .build();
    }

    @Bean
    public Executor executor(
            @Value("${app.config.executor.core-pool-size}") final int corePoolSize,
            @Value("${app.config.executor.queue-capacity}") final int queueCapacity,
            @Value("${app.config.executor.max-pool-size}") final int maxPoolSize) {
        final var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setMaxPoolSize(maxPoolSize);
        executor.initialize();
        return executor;
    }

    @Bean
    public ObservedAspect observedAspect(final ObservationRegistry observationRegistry) {
        return new ObservedAspect(observationRegistry);
    }
}
