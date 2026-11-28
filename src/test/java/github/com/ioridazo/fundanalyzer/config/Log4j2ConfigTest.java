package github.com.ioridazo.fundanalyzer.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class Log4j2ConfigTest {

    @DisplayName("HTTP クライアントのログは、リクエスト URL（API キー）を出さない WARN 以上に抑える")
    @ParameterizedTest
    @ValueSource(strings = {"log4j2-spring.xml", "log4j2-spring-dev.xml"})
    void httpClientLoggerIsRestricted(final String file) throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(file)) {
            final var loggers = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(in).getElementsByTagName("Logger");
            String level = null;
            for (int i = 0; i < loggers.getLength(); i++) {
                final Element logger = (Element) loggers.item(i);
                if ("org.apache.hc".equals(logger.getAttribute("name"))) {
                    level = logger.getAttribute("level");
                }
            }
            assertTrue(Set.of("warn", "error", "fatal", "off").contains(String.valueOf(level).toLowerCase()), file);
        }
    }
}
