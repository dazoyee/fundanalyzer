package github.com.ioridazo.fundanalyzer.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase B0 プロトタイプ確認用のスマホスクリーンショット手動取得テスト。
 *
 * <p>外部で起動済の Spring Boot（localhost:8889）に直接アクセスしてスクショを保存する。
 * 通常テストでは実行されないよう @Tag("manual-screenshot") を付与する。
 *
 * <p>事前条件: ./mvnw spring-boot:run などで localhost:8889 が動作していること。
 *
 * <p>実行方法（手動確認用・既定の出力先）: ./mvnw test -Dtest=ManualMobileScreenshotTest -Dgroups=manual-screenshot -DfailIfNoTests=false
 *
 * <p>基準画像は書き換えない。基準画像の更新は {@link MobileScreenshotRegressionTest} の
 * -DupdateBaselines=true で行う（dev サーバと SpringBootTest では DB の内容・設定・フォントが
 * 異なり得るため、基準の撮影元をテスト本体に一本化している）。
 *
 * <p>出力: target/manual-screenshots/&lt;screen&gt;-{mobile,desktop}.png
 */
@Tag("manual-screenshot")
@Tag("playwright")
@DisplayName("Phase B0 プロトタイプ確認用スクショ取得")
class ManualMobileScreenshotTest {

    private static final String BASE = "http://localhost:8889/fundanalyzer";
    private static final Path SHOT_DIR = Paths.get("target", "manual-screenshots");

    private static Playwright playwright;
    private static Browser browser;

    private static Path outputDir() {
        return SHOT_DIR;
    }

    @BeforeAll
    static void setupClass() throws Exception {
        // 事前ヘルスチェック: dev サーバー起動済か確認
        final HttpURLConnection conn = (HttpURLConnection) URI.create(BASE + "/v3/index").toURL().openConnection();
        conn.setConnectTimeout(2000);
        conn.setReadTimeout(5000);
        conn.setRequestMethod("GET");
        try {
            final int code = conn.getResponseCode();
            Assumptions.assumeTrue(code == 200, "localhost:8889 dev サーバーが起動していない (HTTP " + code + ")");
        } catch (final Exception e) {
            Assumptions.abort("localhost:8889 dev サーバーが起動していない: " + e.getMessage());
        } finally {
            conn.disconnect();
        }

        playwright = Playwright.create();
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
        outputDir().toFile().mkdirs();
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

    private static byte[] cdpFullPageScreenshot(final Page page) {
        // viewport だけをスクショ（フルページは aside translate などで誤判定する場合あり）
        final com.microsoft.playwright.CDPSession cdp = page.context().newCDPSession(page);
        final com.google.gson.JsonObject params = new com.google.gson.JsonObject();
        params.addProperty("format", "png");
        params.addProperty("captureBeyondViewport", false);
        final com.google.gson.JsonObject result = cdp.send("Page.captureScreenshot", params);
        cdp.detach();
        final String base64 = result.get("data").getAsString();
        return java.util.Base64.getDecoder().decode(base64);
    }

    private static String dumpPageState(final Page page) {
        final Object data = page.evaluate(
                "() => ({title: document.title, url: location.href, bodyClass: document.body.className, "
                + "asideTranslate: (document.querySelector('aside') ? getComputedStyle(document.querySelector('aside')).transform : null), "
                + "navMobileExists: !!document.querySelector('nav[aria-label=\"モバイルナビ\"]'), "
                + "h1: document.querySelector('h1') ? document.querySelector('h1').innerText : null, "
                + "mainCardCount: document.querySelectorAll('[data-mobile-card]').length, "
                + "tableHidden: document.querySelector('table') ? getComputedStyle(document.querySelector('table').closest('div')).display : null, "
                + "documentHeight: document.documentElement.scrollHeight, "
                + "documentWidth: document.documentElement.scrollWidth"
                + "})");
        return String.valueOf(data);
    }

    @Test
    @DisplayName("index 画面 mobile 390x844 のフルページスクショを撮る")
    void shootIndexMobile() throws Exception {
        try (BrowserContext ctx = browser.newContext();
             Page page = ctx.newPage()) {
            page.setViewportSize(390, 844);
            page.setDefaultNavigationTimeout(15_000);
            try {
                page.navigate(BASE + "/v3/index", new Page.NavigateOptions().setWaitUntil(com.microsoft.playwright.options.WaitUntilState.COMMIT).setTimeout(15_000));
            } catch (final Exception ignored) {
                // navigate may time out; we still try to capture whatever rendered
            }
            page.waitForTimeout(3500);

            System.out.println("[ManualScreenshot mobile] state=" + dumpPageState(page));

            final byte[] bytes = cdpFullPageScreenshot(page);
            final Path out = outputDir().resolve("index-mobile.png");
            java.nio.file.Files.write(out, bytes);
            assertTrue(out.toFile().exists(), "mobile スクショ書き出しに失敗: " + out);
        }
    }

    @Test
    @DisplayName("index 画面 desktop 1280x800 のフルページスクショを撮る")
    void shootIndexDesktop() throws Exception {
        try (BrowserContext ctx = browser.newContext();
             Page page = ctx.newPage()) {
            page.setViewportSize(1280, 800);
            page.setDefaultNavigationTimeout(15_000);
            try {
                page.navigate(BASE + "/v3/index", new Page.NavigateOptions().setWaitUntil(com.microsoft.playwright.options.WaitUntilState.COMMIT).setTimeout(15_000));
            } catch (final Exception ignored) {
                // navigate may time out; we still try to capture whatever rendered
            }
            page.waitForTimeout(3500);

            System.out.println("[ManualScreenshot desktop] state=" + dumpPageState(page));

            final byte[] bytes = cdpFullPageScreenshot(page);
            final Path out = outputDir().resolve("index-desktop.png");
            java.nio.file.Files.write(out, bytes);
            assertTrue(out.toFile().exists(), "desktop スクショ書き出しに失敗: " + out);
        }
    }

    private void shootMobile(final String label, final String path) throws Exception {
        shootViewport(label, path, 390, 844, "mobile");
    }

    private void shootDesktop(final String label, final String path) throws Exception {
        shootViewport(label, path, 1280, 800, "desktop");
    }

    private void shootViewport(final String label, final String path, final int width, final int height, final String viewport) throws Exception {
        try (BrowserContext ctx = browser.newContext();
             Page page = ctx.newPage()) {
            page.setViewportSize(width, height);
            page.setDefaultNavigationTimeout(15_000);
            try {
                page.navigate(BASE + path, new Page.NavigateOptions().setWaitUntil(com.microsoft.playwright.options.WaitUntilState.COMMIT).setTimeout(15_000));
            } catch (final Exception ignored) {
                // navigate may time out; we still try to capture whatever rendered
            }
            page.waitForTimeout(6000);

            System.out.println("[ManualScreenshot " + label + "/" + viewport + "] state=" + dumpPageState(page));

            final byte[] bytes = cdpFullPageScreenshot(page);
            final Path out = outputDir().resolve(label + "-" + viewport + ".png");
            java.nio.file.Files.write(out, bytes);
            assertTrue(out.toFile().exists(), label + "/" + viewport + " スクショ書き出しに失敗: " + out);
        }
    }

    @Test
    @DisplayName("edinet-list 画面 mobile 390x844")
    void shootEdinetListMobile() throws Exception {
        shootMobile("edinet-list", "/v3/edinet-list");
    }

    @Test
    @DisplayName("edinet-list 画面 desktop 1280x800")
    void shootEdinetListDesktop() throws Exception {
        shootDesktop("edinet-list", "/v3/edinet-list");
    }

    @Test
    @DisplayName("edinet-list-detail 画面 mobile 390x844")
    void shootEdinetListDetailMobile() throws Exception {
        // 過去の TemplateInputException (documentDetailList の null 要素起因) は
        // commit 6db2fd07 で EdinetDetailPresenter#sanitize() + th:if ガードにより解消済み。
        shootMobile("edinet-list-detail", "/v3/edinet-list-detail?submitDate=2026-03-25");
    }

    @Test
    @DisplayName("edinet-list-detail 画面 desktop 1280x800")
    void shootEdinetListDetailDesktop() throws Exception {
        shootDesktop("edinet-list-detail", "/v3/edinet-list-detail?submitDate=2026-03-25");
    }

    @Test
    @DisplayName("corporate 画面 mobile 390x844")
    void shootCorporateMobile() throws Exception {
        shootMobile("corporate", "/v3/corporate?code=9001");
    }

    @Test
    @DisplayName("corporate 画面 desktop 1280x800")
    void shootCorporateDesktop() throws Exception {
        shootDesktop("corporate", "/v3/corporate?code=9001");
    }
}
