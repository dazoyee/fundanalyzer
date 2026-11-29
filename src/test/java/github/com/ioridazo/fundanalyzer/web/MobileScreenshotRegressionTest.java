package github.com.ioridazo.fundanalyzer.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.ViewFilterSettingSpecification;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 画面の PNG ビジュアルリグレッションテスト。
 *
 * <p>5 画面 × 2 viewport（desktop 1280x800・mobile 390x844）× 2 テーマ（light・dark）= 20 ケースで、
 * 基準画像と現在のスクリーンショットを ARGB 単位で比較し、差分ピクセル比率が
 * {@value #MAX_DIFF_PIXEL_RATIO_PERCENT}% を超えたら失敗とする。
 *
 * <p>基準画像: src/test/resources/playwright-baselines/&lt;screen&gt;-&lt;viewport&gt;[-dark].png
 * <p>差分出力: target/playwright-snapshots/diff-&lt;screen&gt;-&lt;viewport&gt;[-dark]{,-baseline,-current}.png
 *
 * <p>基準画像は、このテストが SpringBootTest で起動したアプリ（H2 と seed）を Playwright Chromium で撮ったものであり、
 * 撮影した環境（OS・フォント・Chromium）が変わると一致しない。基準の撮影元は macOS の Chromium で、
 * 別の OS では撮り直してから使う。画面の見た目を意図して変えたときも次のコマンドで撮り直し、
 * 差分を目視してから採用する。
 * <pre>
 * ./mvnw test -Dtest=MobileScreenshotRegressionTest -DupdateBaselines=true -DexcludedGroups=
 * </pre>
 * {@link ManualMobileScreenshotTest} は起動済みの dev サーバを撮る確認用で、基準画像は書き換えない。
 *
 * <p>許容値は 0.1%。同じ環境・同じコードで繰り返し撮影した差分比率は全 20 枚で 0.0000% と実測しており、
 * 揺れの余地は無い。CSS フレームワークの更新による 1px 級の枠線・影・角丸の変化（0.01〜0.1% 程度）も拾えるよう、
 * 画面全体の 2% ではなく 0.1% に絞っている。
 *
 * <p>揺れる表示（フッターのバージョン、会社リスト更新日、株価の未更新日数）は撮影前に固定文字列へ差し替える
 * （{@link ScreenshotSupport#freezeVolatileContent}）。割安度ランキングは seed の評価日が古いため、
 * {@code ranking-exclude-days} を十分大きくして seed を表示させる。
 *
 * <p>本テストはサイズの大きい Chromium バイナリを取得するため playwright グループに属する。
 * 通常ビルドから除外する場合は -DexcludedGroups=playwright を指定する。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.config.view.analysis.ranking-exclude-days=100000",
                "app.config.view.edinet-list.size=100000"})
@Tag("playwright")
@DisplayName("画面 PNG ビジュアルリグレッション")
class MobileScreenshotRegressionTest {

    private static final Path BASELINE_DIR = Paths.get("src", "test", "resources", "playwright-baselines");
    private static final Path DIFF_DIR = Paths.get("target", "playwright-snapshots");
    private static final double MAX_DIFF_PIXEL_RATIO = 0.001;
    private static final double MAX_DIFF_PIXEL_RATIO_PERCENT = MAX_DIFF_PIXEL_RATIO * 100.0;
    private static final boolean UPDATE_BASELINES = Boolean.getBoolean("updateBaselines");
    private static final int DIFF_HIGHLIGHT_ARGB = 0xFFFF0000;
    private static final int TRANSPARENT_ARGB = 0x00000000;

    private static final int CORPORATE_SIZE_ALL = 100_000;

    private static Playwright playwright;
    private static Browser browser;

    @LocalServerPort
    int port;

    @Autowired
    private ViewFilterSettingSpecification viewFilterSettingSpecification;

    private Integer originalCorporateSize;

    @BeforeEach
    void widenCorporateRange() {
        originalCorporateSize = viewFilterSettingSpecification.findSetting().corporateSize();
        viewFilterSettingSpecification.updateSetting(null, null, null, null, CORPORATE_SIZE_ALL);
    }

    @AfterEach
    void restoreCorporateRange() {
        viewFilterSettingSpecification.updateSetting(null, null, null, null, originalCorporateSize);
    }

    @BeforeAll
    static void setupClass() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
        DIFF_DIR.toFile().mkdirs();
    }

    @AfterAll
    static void teardownClass() {
        if (browser != null) {
            browser.close();
        }
        if (playwright != null) {
            playwright.close();
        }
    }

    static Stream<Arguments> screenViewportThemeMatrix() {
        return ScreenshotSupport.screenViewportMatrix().flatMap(a -> {
            final Object[] v = a.get();
            return Stream.of(
                    Arguments.of(v[0], v[1], v[2], v[3], v[4], false),
                    Arguments.of(v[0], v[1], v[2], v[3], v[4], true));
        });
    }

    @ParameterizedTest(name = "{0} / {2} ({3}x{4}) dark={5}")
    @MethodSource("screenViewportThemeMatrix")
    @DisplayName("baseline と現スクショの差分が許容閾値以下であることを確認")
    void compareScreenshotAgainstBaseline(
            final String screenName,
            final String path,
            final String viewportName,
            final int width,
            final int height,
            final boolean dark) throws IOException {
        final String shotName = screenName + "-" + viewportName + (dark ? "-dark" : "");
        final Path baselinePath = BASELINE_DIR.resolve(shotName + ".png");
        if (UPDATE_BASELINES) {
            writeBaseline(path, width, height, dark, baselinePath);
            return;
        }
        assertTrue(baselinePath.toFile().exists(),
                "baseline が存在しない: " + baselinePath
                        + " (-DupdateBaselines=true で実行して再生成すること)");

        final byte[] currentBytes = shoot(path, width, height, dark);
        final BufferedImage baseline = ImageIO.read(baselinePath.toFile());
        assertNotNull(baseline, "baseline 読み込み失敗: " + baselinePath);
        final BufferedImage current = ImageIO.read(new ByteArrayInputStream(currentBytes));
        assertNotNull(current, "現スクショの PNG 読み込み失敗 (" + shotName + ")");

        if (baseline.getWidth() != current.getWidth() || baseline.getHeight() != current.getHeight()) {
            writeDiffArtifacts(shotName, currentBytes, baseline, null);
            fail(String.format(
                    "サイズ不一致 baseline=%dx%d current=%dx%d (artifacts: %s)",
                    baseline.getWidth(), baseline.getHeight(),
                    current.getWidth(), current.getHeight(),
                    DIFF_DIR.toAbsolutePath()));
        }

        final BufferedImage diff = new BufferedImage(
                current.getWidth(), current.getHeight(), BufferedImage.TYPE_INT_ARGB);
        final long total = (long) current.getWidth() * current.getHeight();
        long diffCount = 0;
        for (int y = 0; y < current.getHeight(); y++) {
            for (int x = 0; x < current.getWidth(); x++) {
                final int b = baseline.getRGB(x, y);
                final int c = current.getRGB(x, y);
                if (b == c) {
                    diff.setRGB(x, y, TRANSPARENT_ARGB);
                } else {
                    diff.setRGB(x, y, DIFF_HIGHLIGHT_ARGB);
                    diffCount++;
                }
            }
        }
        final double ratio = (double) diffCount / total;
        System.out.printf("[ScreenshotDiff] %s ratio=%.4f%% (%d / %d)%n", shotName, ratio * 100.0, diffCount, total);
        Files.writeString(DIFF_DIR.resolve("ratio-" + shotName + ".txt"), String.format("%.4f%n", ratio * 100.0));
        if (ratio > MAX_DIFF_PIXEL_RATIO) {
            writeDiffArtifacts(shotName, currentBytes, baseline, diff);
            fail(String.format(
                    "差分比率 %.4f%% が許容閾値 %.2f%% を超過 (差分 %d / 総 %d, artifacts: %s)",
                    ratio * 100.0, MAX_DIFF_PIXEL_RATIO_PERCENT, diffCount, total,
                    DIFF_DIR.toAbsolutePath()));
        }
    }

    private byte[] shoot(final String path, final int width, final int height, final boolean dark) {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, dark);
             Page page = ctx.newPage()) {
            ScreenshotSupport.open(page, "http://localhost:" + port + "/fundanalyzer" + path, width, height);
            return ScreenshotSupport.captureViewport(page);
        }
    }

    private void writeBaseline(
            final String path,
            final int width,
            final int height,
            final boolean dark,
            final Path baselinePath) throws IOException {
        Files.createDirectories(BASELINE_DIR);
        Files.write(baselinePath, shoot(path, width, height, dark));
    }

    /**
     * 差分発生時の調査用アーティファクトを {@link #DIFF_DIR} に書き出す。
     *
     * @param shotName 画像名（画面・viewport・テーマ）
     * @param currentBytes 現スクショ PNG バイナリ
     * @param baseline baseline 画像
     * @param diff 差分強調画像（サイズ不一致時は null）
     * @throws IOException PNG 書き出し失敗時
     */
    private static void writeDiffArtifacts(
            final String shotName,
            final byte[] currentBytes,
            final BufferedImage baseline,
            final BufferedImage diff) throws IOException {
        final String prefix = "diff-" + shotName;
        Files.write(DIFF_DIR.resolve(prefix + "-current.png"), currentBytes);
        ImageIO.write(baseline, "png", DIFF_DIR.resolve(prefix + "-baseline.png").toFile());
        if (diff != null) {
            ImageIO.write(diff, "png", DIFF_DIR.resolve(prefix + ".png").toFile());
        }
    }
}
