package github.com.ioridazo.fundanalyzer.client;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Property;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * テスト中に出力されたログ（メッセージと例外のスタックトレース）を文字列として集める。
 */
public final class LogCapture implements AutoCloseable {

    private final LoggerContext context;
    private final Configuration configuration;
    private final Level originalLevel;
    private final List<String> lines = Collections.synchronizedList(new ArrayList<>());
    private final Appender appender;

    /**
     * 本番と同じ INFO 以上のログを集める。
     */
    public LogCapture() {
        this(Level.INFO);
    }

    /**
     * @param level 集めるログの最低レベル
     */
    public LogCapture(final Level level) {
        this(level, new String[0]);
    }

    /**
     * @param level            集めるログの最低レベル
     * @param excludedLoggers  集めないロガー名の接頭辞
     */
    public LogCapture(final Level level, final String... excludedLoggers) {
        this.context = LoggerContext.getContext(false);
        this.configuration = context.getConfiguration();
        this.originalLevel = configuration.getRootLogger().getLevel();
        this.appender = new AbstractAppender("log-capture", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(final LogEvent event) {
                // テスト用のサーバ側が受けたリクエストを出すログは、クライアントのログではないため除く
                if (event.getLoggerName() != null && event.getLoggerName().startsWith("okhttp3.mockwebserver")) {
                    return;
                }
                for (final String excluded : excludedLoggers) {
                    if (event.getLoggerName() != null && event.getLoggerName().startsWith(excluded)) {
                        return;
                    }
                }
                final StringBuilder builder = new StringBuilder(event.getMessage().getFormattedMessage());
                if (event.getThrown() != null) {
                    final StringWriter writer = new StringWriter();
                    event.getThrown().printStackTrace(new PrintWriter(writer));
                    builder.append('\n').append(writer);
                }
                lines.add(builder.toString());
            }
        };
        appender.start();
        configuration.getRootLogger().addAppender(appender, level, null);
        configuration.getRootLogger().setLevel(level);
        context.updateLoggers();
    }

    /**
     * @return 出力されたログ全体
     */
    public String text() {
        synchronized (lines) {
            return String.join("\n", lines);
        }
    }

    @Override
    public void close() {
        configuration.getRootLogger().removeAppender(appender.getName());
        configuration.getRootLogger().setLevel(originalLevel);
        context.updateLoggers();
        appender.stop();
    }

    /**
     * 例外の連鎖すべてのメッセージとスタックトレースを連結した文字列にする。
     *
     * @param throwable 例外
     * @return メッセージとスタックトレース
     */
    public static String describe(final Throwable throwable) {
        final StringWriter writer = new StringWriter();
        final PrintWriter printer = new PrintWriter(writer);
        for (Throwable t = throwable; t != null; t = t.getCause()) {
            printer.println(t.getClass().getName() + ": " + t.getMessage());
        }
        throwable.printStackTrace(printer);
        printer.flush();
        return writer.toString();
    }
}
