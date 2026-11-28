package github.com.ioridazo.fundanalyzer.web;

import com.google.gson.JsonObject;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.WaitUntilState;

import java.util.Base64;
import java.util.stream.Stream;

import org.junit.jupiter.params.provider.Arguments;

/**
 * Playwright の画面回帰テスト（スクリーンショット比較・計算済みスタイル比較）が共有する撮影の共通処理。
 *
 * <p>実行のたびに変わる表示（フッターのバージョン、会社リスト更新日、株価の未更新日数）は
 * {@link #freezeVolatileContent(Page)} で固定文字列に差し替え、アニメーションを止めてから撮影する。
 * ダークモードは、アプリが参照する localStorage キー {@value #DARK_MODE_STORAGE_KEY} を
 * ページ読み込み前に書き込んで切り替える。
 */
final class ScreenshotSupport {

    /** ダークモード設定を保持する localStorage キー（layout-v2.html の Alpine 状態と一致させる）。 */
    static final String DARK_MODE_STORAGE_KEY = "fundanalyzer.dark-mode";

    static final int NAVIGATION_TIMEOUT_MS = 15_000;
    static final int RENDER_WAIT_MS = 6_000;

    private static final String FREEZE_SCRIPT = """
            () => {
              const style = document.createElement('style');
              style.textContent = '*,*::before,*::after{animation:none!important;transition:none!important;caret-color:transparent!important}';
              document.head.appendChild(style);
              document.querySelectorAll('footer span').forEach(el => {
                if (/^v\\d/.test(el.textContent.trim())) { el.textContent = 'v0.0.0'; }
              });
              document.querySelectorAll('span.font-semibold').forEach(label => {
                if (label.textContent.includes('会社リスト更新日')) {
                  const value = label.nextElementSibling;
                  if (value) { value.textContent = '2000-01-01 00:00:00'; }
                }
              });
              document.querySelectorAll('section.border-amber-200 span').forEach(el => {
                el.textContent = el.textContent.replace(/\\(\\d+日\\)/, '(0日)');
              });
            }
            """;

    private ScreenshotSupport() {
    }

    /**
     * 画面 × 表示幅のマトリクス（5 画面 × desktop・mobile）。
     *
     * @return 画面名、パス、表示幅名、幅、高さ
     */
    static Stream<Arguments> screenViewportMatrix() {
        final Object[][] screens = {
                {"index", "/v3/index"},
                {"analysis", "/v3/analysis"},
                {"edinet-list", "/v3/edinet-list"},
                {"edinet-list-detail", "/v3/edinet-list-detail?submitDate=2026-03-25"},
                {"corporate", "/v3/corporate?code=9001"},
        };
        return Stream.of(screens).flatMap(s -> Stream.of(
                Arguments.of(s[0], s[1], "desktop", 1280, 800),
                Arguments.of(s[0], s[1], "mobile", 390, 844)));
    }

    /**
     * 指定のテーマと表示幅で新しいコンテキストを作る。
     *
     * @param browser ブラウザ
     * @param dark ダークモードにするか
     * @return コンテキスト
     */
    static BrowserContext newContext(final Browser browser, final boolean dark) {
        final BrowserContext ctx = browser.newContext(new Browser.NewContextOptions()
                .setColorScheme(dark ? ColorScheme.DARK : ColorScheme.LIGHT));
        ctx.addInitScript("localStorage.setItem('" + DARK_MODE_STORAGE_KEY + "', '" + dark + "')");
        return ctx;
    }

    /**
     * 画面を開き、描画を待って揺れる表示を固定する。
     *
     * @param page ページ
     * @param url 画面の URL
     * @param width 表示幅
     * @param height 表示高さ
     */
    static void open(final Page page, final String url, final int width, final int height) {
        page.setViewportSize(width, height);
        page.setDefaultNavigationTimeout(NAVIGATION_TIMEOUT_MS);
        try {
            page.navigate(url, new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.COMMIT).setTimeout(NAVIGATION_TIMEOUT_MS));
        } catch (final Exception ignored) {
            // COMMIT 到達後の段階的レンダリングを待つため、遷移タイムアウトは許容する
        }
        page.waitForTimeout(RENDER_WAIT_MS);
        freezeVolatileContent(page);
    }

    /**
     * 実行のたびに変わる表示を固定文字列に差し替え、アニメーションを止める。
     *
     * @param page ページ
     */
    static void freezeVolatileContent(final Page page) {
        page.evaluate(FREEZE_SCRIPT);
    }

    /**
     * CDP 経由で viewport のスクリーンショットを撮る。Playwright 標準の screenshot は fonts.ready を待ち、
     * Web フォントの遅延読み込みでタイムアウトするため、Page.captureScreenshot を直接呼ぶ。
     *
     * @param page ページ
     * @return PNG バイナリ
     */
    static byte[] captureViewport(final Page page) {
        final CDPSession cdp = page.context().newCDPSession(page);
        final JsonObject params = new JsonObject();
        params.addProperty("format", "png");
        params.addProperty("captureBeyondViewport", false);
        final JsonObject result = cdp.send("Page.captureScreenshot", params);
        cdp.detach();
        return Base64.getDecoder().decode(result.get("data").getAsString());
    }
}
