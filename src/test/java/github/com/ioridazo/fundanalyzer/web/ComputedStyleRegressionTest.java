package github.com.ioridazo.fundanalyzer.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.ViewFilterSettingSpecification;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 静止画の比較では検知しにくい見た目の回帰を、{@code getComputedStyle} の実測値で固定するテスト。
 *
 * <p>CSS フレームワークの更新で既定値が変わりやすい項目を対象にする。
 * ボタンの cursor、色指定のない border の色（preflight の既定色）、角丸、影、ダークモード切替時の背景色。
 * 期待値は Tailwind CSS 3 でビルドした現行の画面から実測した値で、色は {@code rgb()} 表記の文字列として比較する。
 * 意図して見た目を変えたときは、失敗メッセージの実測値を確認してから期待値を更新する。
 *
 * <p>本テストは playwright グループに属する。通常ビルドから除外する場合は -DexcludedGroups=playwright を指定する。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.config.view.analysis.ranking-exclude-days=100000",
                "app.config.view.edinet-list.size=100000"})
@Tag("playwright")
@DisplayName("計算済みスタイルの回帰（cursor・border・角丸・影・ダークモード）")
class ComputedStyleRegressionTest {

    private static final String TOGGLE = "button[aria-label='ダークモード切替']";
    private static final String SHADOW_SM = "rgba(0, 0, 0, 0) 0px 0px 0px 0px, rgba(0, 0, 0, 0) 0px 0px 0px 0px, "
            + "rgba(0, 0, 0, 0.05) 0px 1px 2px 0px";
    private static final String SHADOW_LG = "rgba(0, 0, 0, 0) 0px 0px 0px 0px, rgba(0, 0, 0, 0) 0px 0px 0px 0px, "
            + "rgba(0, 0, 0, 0.1) 0px 10px 15px -3px, rgba(0, 0, 0, 0.1) 0px 4px 6px -4px";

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
        browser = playwright.chromium().launch();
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

    private Page open(final BrowserContext ctx, final String path, final int width) {
        final Page page = ctx.newPage();
        ScreenshotSupport.open(page, "http://localhost:" + port + "/fundanalyzer" + path, width, 800);
        return page;
    }

    private static String style(final Page page, final String selector, final String property) {
        return (String) page.locator(selector).first().evaluate(
                "(el, p) => getComputedStyle(el)[p]", property);
    }

    @Test
    @DisplayName("主要画面の button はすべて cursor が pointer")
    void buttonsHavePointerCursor() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, false)) {
            for (final String path : new String[] {"/v3/index", "/v3/edinet-list", "/v3/analysis"}) {
                try (Page page = open(ctx, path, 1280)) {
                    final Object bad = page.evaluate("""
                            () => [...document.querySelectorAll('button:not([disabled])')]
                              .filter(b => getComputedStyle(b).cursor !== 'pointer')
                              .map(b => b.outerHTML.slice(0, 80))
                            """);
                    assertEquals("[]", String.valueOf(bad), path + " に cursor が pointer でない button がある");
                    assertTrue((Integer) page.evaluate("document.querySelectorAll('button').length") > 0, path);
                }
            }
        }
    }

    @Test
    @DisplayName("ライトの body 背景・文字色と、色指定なし border の既定色")
    void lightBaseColors() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, false);
             Page page = open(ctx, "/v3/index", 1280)) {
            assertEquals("rgb(248, 250, 252)", style(page, "body", "backgroundColor"));
            assertEquals("rgb(15, 23, 42)", style(page, "body", "color"));
            // border 色を指定しない要素の border-color は preflight の既定色（gray-200）
            assertEquals("rgb(229, 231, 235)", style(page, TOGGLE, "borderTopColor"));
            assertEquals("0px", style(page, TOGGLE, "borderTopWidth"));
        }
    }

    @Test
    @DisplayName("ダークの body 背景・文字色と、色指定なし border の既定色")
    void darkBaseColors() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, true);
             Page page = open(ctx, "/v3/index", 1280)) {
            assertEquals("rgb(15, 23, 42)", style(page, "body", "backgroundColor"));
            assertEquals("rgb(241, 245, 249)", style(page, "body", "color"));
            assertEquals("rgb(229, 231, 235)", style(page, TOGGLE, "borderTopColor"));
        }
    }

    @Test
    @DisplayName("ダークモード切替ボタンで背景色が切り替わり、設定が localStorage に残る")
    void darkModeToggleChangesBackground() {
        // newContext の初期化スクリプトは毎回ライト固定にするため、素のコンテキストで確かめる
        try (BrowserContext ctx = browser.newContext(new Browser.NewContextOptions()
                .setColorScheme(com.microsoft.playwright.options.ColorScheme.LIGHT));
             Page page = open(ctx, "/v3/index", 1280)) {
            assertEquals("rgb(248, 250, 252)", style(page, "body", "backgroundColor"));
            page.locator(TOGGLE).click();
            page.waitForTimeout(500);
            assertTrue((Boolean) page.evaluate("document.documentElement.classList.contains('dark')"));
            assertEquals("rgb(15, 23, 42)", style(page, "body", "backgroundColor"));
            assertEquals("rgb(30, 41, 59)", style(page, "aside", "backgroundColor"));
            assertEquals("true", page.evaluate(
                    "localStorage.getItem('" + ScreenshotSupport.DARK_MODE_STORAGE_KEY + "')"));
            page.locator(TOGGLE).click();
            page.waitForTimeout(500);
            assertEquals("rgb(248, 250, 252)", style(page, "body", "backgroundColor"));
            assertEquals("false", page.evaluate(
                    "localStorage.getItem('" + ScreenshotSupport.DARK_MODE_STORAGE_KEY + "')"));
        }
    }

    @Test
    @DisplayName("角丸・影・border 色（ライト）")
    void radiusShadowBorderLight() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, false)) {
            try (Page page = open(ctx, "/v3/index", 1280)) {
                assertEquals("6px", style(page, TOGGLE, "borderRadius"));
                final String card = "section.rounded-2xl.shadow-sm";
                assertEquals("16px", style(page, card, "borderRadius"));
                assertEquals(SHADOW_SM, style(page, card, "boxShadow"));
                assertEquals("1px", style(page, card, "borderTopWidth"));
                assertEquals("rgb(226, 232, 240)", style(page, card, "borderTopColor"));
                assertEquals("rgb(255, 255, 255)", style(page, card, "backgroundColor"));
            }
            try (Page page = open(ctx, "/v3/edinet-list", 1280)) {
                final String button = "button.w-full.rounded.border-slate-300";
                assertEquals("4px", style(page, button, "borderRadius"));
                assertEquals("rgb(203, 213, 225)", style(page, button, "borderTopColor"));
                assertEquals("rgb(255, 255, 255)", style(page, button, "backgroundColor"));
            }
            try (Page page = open(ctx, "/v3/analysis", 1280)) {
                final String alert = "section.border-amber-200";
                assertEquals("12px", style(page, alert, "borderRadius"));
                assertEquals("rgb(253, 230, 138)", style(page, alert, "borderTopColor"));
                assertEquals("rgb(255, 251, 235)", style(page, alert, "backgroundColor"));
                final String panel = "section.overflow-hidden.rounded-xl.shadow-sm";
                assertEquals("12px", style(page, panel, "borderRadius"));
                assertEquals(SHADOW_SM, style(page, panel, "boxShadow"));
            }
            try (Page page = open(ctx, "/v3/index", 390)) {
                final String fab = "button.rounded-full.shadow-lg";
                assertEquals("9999px", style(page, fab, "borderRadius"));
                assertEquals(SHADOW_LG, style(page, fab, "boxShadow"));
            }
        }
    }

    @Test
    @DisplayName("border 色・半透明色（ダーク）")
    void borderColorDark() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, true)) {
            try (Page page = open(ctx, "/v3/index", 1280)) {
                final String card = "section.rounded-2xl.shadow-sm";
                assertEquals("rgb(51, 65, 85)", style(page, card, "borderTopColor"));
                assertEquals("rgb(30, 41, 59)", style(page, card, "backgroundColor"));
            }
            try (Page page = open(ctx, "/v3/edinet-list", 1280)) {
                final String button = "button.w-full.rounded.border-slate-300";
                assertEquals("rgb(71, 85, 105)", style(page, button, "borderTopColor"));
                assertEquals("rgb(30, 41, 59)", style(page, button, "backgroundColor"));
            }
            try (Page page = open(ctx, "/v3/analysis", 1280)) {
                final String alert = "section.border-amber-200";
                assertEquals("rgba(245, 158, 11, 0.4)", style(page, alert, "borderTopColor"));
                assertEquals("rgba(245, 158, 11, 0.1)", style(page, alert, "backgroundColor"));
            }
        }
    }
}
