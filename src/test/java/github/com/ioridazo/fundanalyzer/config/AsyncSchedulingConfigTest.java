package github.com.ioridazo.fundanalyzer.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本番の設定（application.yml と AppConfig）に対する、非同期実行器とスケジューラの検証。
 */
class AsyncSchedulingConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    TaskExecutionAutoConfiguration.class,
                    TaskSchedulingAutoConfiguration.class))
            .withUserConfiguration(TestConfig.class);

    @Test
    @DisplayName("@Async メソッドは仮想スレッドで実行され、自前の executor Bean は存在しない")
    void async_runsOnVirtualThread() {
        runner.run(context -> {
            final AsyncProbe probe = context.getBean(AsyncProbe.class);
            final CountDownLatch done = new CountDownLatch(1);
            probe.run(done, new CountDownLatch(0));

            assertTrue(done.await(5, TimeUnit.SECONDS));
            final Recorder recorder = context.getBean(Recorder.class);
            assertTrue(recorder.virtuals.get(0));
            assertFalse(context.containsBean("executor"));
            assertTrue(context.getBean("applicationTaskExecutor") instanceof SimpleAsyncTaskExecutor);
        });
    }

    @Test
    @DisplayName("@Async の同時実行数は設定の上限（50）を超えず、超えた呼び出しは待機して全件が処理される")
    void async_concurrencyLimitFromYaml() throws InterruptedException {
        assertPeak(runner, 50, 120);
    }

    @Test
    @DisplayName("@Async の同時実行数は上限を小さくしても守られ、待機した処理は失われない")
    void async_concurrencyLimitSmall() throws InterruptedException {
        assertPeak(runner.withPropertyValues("spring.task.execution.simple.concurrency-limit=3"), 3, 10);
    }

    private static void assertPeak(final ApplicationContextRunner target, final int limit, final int total) {
        target.run(context -> {
            final AsyncProbe probe = context.getBean(AsyncProbe.class);
            final Recorder recorder = context.getBean(Recorder.class);
            final CountDownLatch release = new CountDownLatch(1);
            final CountDownLatch done = new CountDownLatch(total);
            final Thread submitter = Thread.ofPlatform().start(() -> {
                for (int i = 0; i < total; i++) {
                    probe.run(done, release);
                }
            });
            TimeUnit.MILLISECONDS.sleep(1500);
            final int peak = recorder.peak.get();
            release.countDown();
            assertTrue(done.await(10, TimeUnit.SECONDS), "待機した処理も全件完了する");
            submitter.join();
            assertEquals(limit, peak);
            assertEquals(total, recorder.threads.size());
        });
    }

    @Test
    @DisplayName("同時刻に起動する @Scheduled は直列に実行される")
    void scheduled_serial() {
        runner.run(context -> {
            final ScheduledProbe probe = context.getBean(ScheduledProbe.class);
            assertTrue(probe.done.await(10, TimeUnit.SECONDS));
            assertEquals(1, probe.peak.get());
            System.out.println("[CHAR] scheduler=" + context.getBean(org.springframework.scheduling.TaskScheduler.class).getClass() + " threads=" + probe.threads);
        });
    }

    @Configuration
    @EnableAsync
    @EnableScheduling
    @Import({AppConfig.class, RestClientProperties.class})
    static class TestConfig {

        @Bean
        io.micrometer.observation.ObservationRegistry observationRegistry() {
            return io.micrometer.observation.ObservationRegistry.create();
        }

        @Bean
        Recorder recorder() {
            return new Recorder();
        }

        @Bean
        AsyncProbe asyncProbe(final Recorder recorder) {
            return new AsyncProbe(recorder);
        }

        @Bean
        ScheduledProbe scheduledProbe() {
            return new ScheduledProbe();
        }
    }

    static class Recorder {
        final List<String> threads = new CopyOnWriteArrayList<>();
        final List<Boolean> virtuals = new CopyOnWriteArrayList<>();
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();
    }

    static class AsyncProbe {
        private final Recorder recorder;

        AsyncProbe(final Recorder recorder) {
            this.recorder = recorder;
        }

        @Async
        public void run(final CountDownLatch done, final CountDownLatch release) {
            recorder.threads.add(Thread.currentThread().getName());
            recorder.virtuals.add(Thread.currentThread().isVirtual());
            recorder.peak.accumulateAndGet(recorder.running.incrementAndGet(), Math::max);
            try {
                release.await();
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                recorder.running.decrementAndGet();
                done.countDown();
            }
        }
    }

    static class ScheduledProbe {
        final List<String> threads = new CopyOnWriteArrayList<>();
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();
        final CountDownLatch done = new CountDownLatch(3);

        @Scheduled(initialDelay = 500, fixedDelay = Long.MAX_VALUE)
        public void first() {
            work();
        }

        @Scheduled(initialDelay = 500, fixedDelay = Long.MAX_VALUE)
        public void second() {
            work();
        }

        @Scheduled(initialDelay = 500, fixedDelay = Long.MAX_VALUE)
        public void third() {
            work();
        }

        private void work() {
            threads.add(Thread.currentThread().getName());
            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
            try {
                TimeUnit.MILLISECONDS.sleep(300);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                running.decrementAndGet();
                done.countDown();
            }
        }
    }
}
