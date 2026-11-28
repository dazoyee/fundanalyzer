package github.com.ioridazo.fundanalyzer.config;

import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class RestClientPropertiesBindingTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withBean(ObservationRegistry.class, ObservationRegistry::create)
            .withUserConfiguration(AppConfig.class);

    @Test
    @DisplayName("コンストラクタバインドで application.yml の値が入る")
    void bindsFromApplicationYml() {
        runner.run(context -> {
            final var properties = context.getBean(RestClientProperties.class);
            final var edinet = properties.restClient().get("edinet");
            assertNotNull(edinet);
            assertEquals("https://api.edinet-fsa.go.jp", edinet.getBaseUri());
            assertEquals(Duration.ofSeconds(5), edinet.getConnectTimeout());
            assertNotNull(properties.restClient().get("jsoup"));
        });
    }

    @Test
    @DisplayName("プロパティで上書きした値が入る")
    void bindsOverride() {
        runner.withPropertyValues(
                "app.config.rest-client.edinet.base-uri=http://localhost:1234",
                "app.config.rest-client.edinet.max-attempts=7"
        ).run(context -> {
            final var edinet = context.getBean(RestClientProperties.class).restClient().get("edinet");
            assertEquals("http://localhost:1234", edinet.getBaseUri());
            assertEquals(7, edinet.getMaxAttempts());
        });
    }
}
