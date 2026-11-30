package github.com.ioridazo.fundanalyzer.client.file;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 起動時の一時物の掃除が、起動完了（ReadinessState.ACCEPTING_TRAFFIC）を遅らせないことを検証する統合テスト。
 */
@SpringBootTest(properties = {
        "management.server.port=",
        "management.endpoints.web.exposure.include=health",
        "spring.main.allow-bean-definition-overriding=true"
})
@DisplayName("起動完了と一時物の掃除の統合テスト")
class StartupReadinessIntegrationTest {

    private static final int HOLD_SECONDS = 15;
    private static final CountDownLatch STARTED = new CountDownLatch(1);
    private static final CountDownLatch RELEASE = new CountDownLatch(1);
    private static final AtomicBoolean FINISHED = new AtomicBoolean();

    /** 掃除の本体が、解放されるまで終わらない FileOperator に差し替える. */
    @TestConfiguration
    static class StalledCleanupConfig {
        @Bean
        FileOperator fileOperator() {
            return new FileOperator() {
                @Override
                void removeTemporaryFiles(final Path edinetRoot, final Path decodeRoot) {
                    STARTED.countDown();
                    try {
                        RELEASE.await(HOLD_SECONDS, TimeUnit.SECONDS);
                    } catch (final InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        FINISHED.set(true);
                    }
                }
            };
        }
    }

    @Autowired
    private ApplicationAvailability availability;

    @AfterAll
    static void releaseCleanup() {
        RELEASE.countDown();
    }

    @Test
    @DisplayName("掃除が終わっていなくても、ReadinessState は ACCEPTING_TRAFFIC になる")
    void readiness_掃除の完了を待たずに受付開始() throws InterruptedException {
        assertEquals(ReadinessState.ACCEPTING_TRAFFIC, availability.getReadinessState());
        assertFalse(FINISHED.get(), "掃除が終わる前に起動が完了していること");
        assertTrue(STARTED.await(HOLD_SECONDS, TimeUnit.SECONDS), "掃除が開始されること");
    }
}
