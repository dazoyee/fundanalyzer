package github.com.ioridazo.fundanalyzer.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

@ConfigurationProperties("app.config")
public record RestClientProperties(Map<String, Settings> restClient) {

    @Data
    public static class Settings {

        private String baseUri;

        private String userAgent;

        private Duration connectTimeout;

        private Duration readTimeout;

        private Integer maxAttempts;

        private Duration backOff;
    }
}
