package github.com.ioridazo.fundanalyzer.web;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ColorScheme;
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

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 静止画の比較では検知しにくい見た目の回帰を、{@code getComputedStyle} の実測値で守るテスト。
 *
 * <p>値の完全一致ではなく、機能・可読性・操作性の不変条件を確かめる。
 * ボタンの cursor、本文のコントラスト比、ダークモード切替（OS の設定に勝つこと）、角丸、影、
 * フォーム部品の focus 表示を対象にする。
 * 色は、Tailwind の既定パレット（oklch）の値と OKLab 上の色差（ΔE、100 倍の値）で比較する。
 * ブラウザが返す色の表記（oklch・oklab・rgb）に依存しないよう、canvas に描いて sRGB へ変換して読む。
 *
 * <p>本テストは playwright グループに属する。通常ビルドから除外する場合は -DexcludedGroups=playwright を指定する。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.config.view.analysis.ranking-exclude-days=100000",
                "app.config.view.edinet-list.size=100000"})
@Tag("playwright")
@DisplayName("計算済みスタイルの不変条件（cursor・コントラスト・角丸・影・ダークモード・focus）")
class ComputedStyleRegressionTest {

    private static final String TOGGLE = "button[aria-label='ダークモード切替']";
    private static final String SEARCH_INPUT = "input[type=search]";

    /** 色の比較で許容する OKLab 上の色差（100 倍の値）。丸めと色域の差を見込む。 */
    private static final double MAX_DELTA_E = 2.0;
    /** 本文の文字と背景のコントラスト比の下限（WCAG 2.1 AA）。 */
    private static final double MIN_TEXT_CONTRAST = 4.5;
    /** フォーカスリングと背景のコントラスト比の下限（WCAG 2.1 非テキスト）。 */
    private static final double MIN_UI_CONTRAST = 3.0;

    // Tailwind CSS 4 の既定パレット（oklch）。
    private static final Oklch WHITE = new Oklch(1.0, 0.0, 0.0);
    private static final Oklch SLATE_50 = new Oklch(0.984, 0.003, 247.858);
    private static final Oklch SLATE_100 = new Oklch(0.968, 0.007, 247.896);
    private static final Oklch SLATE_200 = new Oklch(0.929, 0.013, 255.508);
    private static final Oklch SLATE_300 = new Oklch(0.869, 0.022, 252.894);
    private static final Oklch SLATE_600 = new Oklch(0.446, 0.043, 257.281);
    private static final Oklch SLATE_700 = new Oklch(0.372, 0.044, 257.287);
    private static final Oklch SLATE_800 = new Oklch(0.279, 0.041, 260.031);
    private static final Oklch SLATE_900 = new Oklch(0.208, 0.042, 265.755);
    private static final Oklch AMBER_200 = new Oklch(0.924, 0.12, 95.746);
    private static final Oklch AMBER_500 = new Oklch(0.769, 0.188, 70.08);
    private static final Oklch BLUE_400 = new Oklch(0.707, 0.165, 254.624);
    private static final Oklch BLUE_600 = new Oklch(0.546, 0.245, 262.881);

    /** 任意の CSS 色（oklch・oklab・color-mix を含む）を、白地・黒地に描いて sRGB と alpha へ変換する。 */
    private static final String TO_RGBA = """
            (css) => {
              const read = (bg) => {
                const c = document.createElement('canvas'); c.width = 1; c.height = 1;
                const x = c.getContext('2d', {willReadFrequently: true});
                x.fillStyle = bg; x.fillRect(0, 0, 1, 1);
                x.fillStyle = css; x.fillRect(0, 0, 1, 1);
                return x.getImageData(0, 0, 1, 1).data;
              };
              const w = read('#fff'), k = read('#000');
              const a = 1 - ((w[0] - k[0]) + (w[1] - k[1]) + (w[2] - k[2])) / (3 * 255);
              if (a <= 0) { return [0, 0, 0, 0]; }
              return [k[0] / a, k[1] / a, k[2] / a, a];
            }
            """;

    /** 計算済みの box-shadow の 1 層（色、x、y、ぼかし、広がり、inset）。 */
    private static final Pattern SHADOW_LAYER = Pattern.compile(
            "((?:rgba?|oklab|oklch|color)\\([^)]*\\))\\s+(-?[\\d.]+)px\\s+(-?[\\d.]+)px\\s+(-?[\\d.]+)px\\s+(-?[\\d.]+)px(\\s+inset)?");

    /** 任意の CSS 色を白地に描いた sRGB へ変換する（半透明色を丸めずに比べるため）。 */
    private static final String OVER_WHITE = """
            (css) => {
              const c = document.createElement('canvas'); c.width = 1; c.height = 1;
              const x = c.getContext('2d', {willReadFrequently: true});
              x.fillStyle = '#fff'; x.fillRect(0, 0, 1, 1);
              x.fillStyle = css; x.fillRect(0, 0, 1, 1);
              const d = x.getImageData(0, 0, 1, 1).data;
              return [d[0], d[1], d[2], 1];
            }
            """;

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

    /** 計算済みスタイルの色を sRGB（0〜255）と alpha（0〜1）で返す。 */
    private static Rgba color(final Page page, final String selector, final String property) {
        final String css = style(page, selector, property);
        return rgba(page, css);
    }

    private static Rgba rgba(final Page page, final String css) {
        final List<?> v = (List<?>) page.evaluate(TO_RGBA, css);
        return new Rgba(((Number) v.get(0)).doubleValue(), ((Number) v.get(1)).doubleValue(),
                ((Number) v.get(2)).doubleValue(), ((Number) v.get(3)).doubleValue());
    }

    private static void assertColor(final Oklch expected, final Rgba actual, final String message) {
        final double delta = actual.deltaE(expected);
        assertTrue(delta <= MAX_DELTA_E, message + ": ΔE=" + String.format("%.2f", delta)
                + " (許容 " + MAX_DELTA_E + ") 実測 " + actual);
    }

    /** 半透明色は、alpha と、白地に重ねた色の両方を比べる。 */
    private static void assertTranslucent(final Page page, final String selector, final String property,
                                          final Oklch expected, final double alpha, final String message) {
        final String css = style(page, selector, property);
        assertEquals(alpha, rgba(page, css).a(), 0.02, message + "の alpha");
        final List<?> flat = (List<?>) page.evaluate(OVER_WHITE, css);
        final Rgba actual = new Rgba(((Number) flat.get(0)).doubleValue(), ((Number) flat.get(1)).doubleValue(),
                ((Number) flat.get(2)).doubleValue(), 1.0);
        final Rgba base = Rgba.of(expected);
        final Rgba expectedFlat = new Rgba(base.r() * alpha + 255 * (1 - alpha), base.g() * alpha + 255 * (1 - alpha),
                base.b() * alpha + 255 * (1 - alpha), 1.0);
        final double delta = actual.deltaE(expectedFlat);
        assertTrue(delta <= MAX_DELTA_E, message + "（白地に重ねた色）: ΔE=" + String.format("%.2f", delta)
                + " (許容 " + MAX_DELTA_E + ") 実測 " + actual);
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
    @DisplayName("ライトの body 背景・文字色と、文字のコントラスト比")
    void lightBaseColors() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, false);
             Page page = open(ctx, "/v3/index", 1280)) {
            final Rgba background = color(page, "body", "backgroundColor");
            final Rgba text = color(page, "body", "color");
            assertColor(SLATE_50, background, "body 背景");
            assertColor(SLATE_900, text, "body 文字");
            assertTrue(text.contrastOn(background) >= MIN_TEXT_CONTRAST,
                    "文字のコントラスト比 " + text.contrastOn(background));
        }
    }

    @Test
    @DisplayName("ダークの body 背景・文字色と、文字のコントラスト比")
    void darkBaseColors() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, true);
             Page page = open(ctx, "/v3/index", 1280)) {
            final Rgba background = color(page, "body", "backgroundColor");
            final Rgba text = color(page, "body", "color");
            assertColor(SLATE_900, background, "body 背景");
            assertColor(SLATE_100, text, "body 文字");
            assertTrue(text.contrastOn(background) >= MIN_TEXT_CONTRAST,
                    "文字のコントラスト比 " + text.contrastOn(background));
        }
    }

    @Test
    @DisplayName("ダークモード切替ボタンで背景色が切り替わり、設定が localStorage に残る")
    void darkModeToggleChangesBackground() {
        // newContext の初期化スクリプトは毎回ライト固定にするため、素のコンテキストで確かめる
        try (BrowserContext ctx = browser.newContext(new Browser.NewContextOptions()
                .setColorScheme(ColorScheme.LIGHT));
             Page page = open(ctx, "/v3/index", 1280)) {
            final Rgba light = color(page, "body", "backgroundColor");
            assertColor(SLATE_50, light, "ライトの body 背景");
            page.locator(TOGGLE).click();
            page.waitForTimeout(500);
            assertTrue((Boolean) page.evaluate("document.documentElement.classList.contains('dark')"));
            final Rgba dark = color(page, "body", "backgroundColor");
            assertColor(SLATE_900, dark, "ダークの body 背景");
            assertTrue(dark.luminance() < light.luminance(), "ダークの背景はライトより暗い");
            assertColor(SLATE_800, color(page, "aside", "backgroundColor"), "ダークの aside 背景");
            assertEquals("true", page.evaluate(
                    "localStorage.getItem('" + ScreenshotSupport.DARK_MODE_STORAGE_KEY + "')"));
            page.locator(TOGGLE).click();
            page.waitForTimeout(500);
            assertColor(SLATE_50, color(page, "body", "backgroundColor"), "ライトへ戻した body 背景");
            assertEquals("false", page.evaluate(
                    "localStorage.getItem('" + ScreenshotSupport.DARK_MODE_STORAGE_KEY + "')"));
        }
    }

    @Test
    @DisplayName("ダークモードは OS の配色設定ではなく、切替ボタンの状態が優先される")
    void darkModeToggleOverridesOsColorScheme() {
        for (final ColorScheme os : new ColorScheme[] {ColorScheme.LIGHT, ColorScheme.DARK}) {
            final boolean osDark = os == ColorScheme.DARK;
            // OS と逆の状態を localStorage に保存した状態で開く
            try (BrowserContext ctx = browser.newContext(new Browser.NewContextOptions().setColorScheme(os))) {
                ctx.addInitScript("localStorage.setItem('" + ScreenshotSupport.DARK_MODE_STORAGE_KEY + "', '"
                        + !osDark + "')");
                try (Page page = open(ctx, "/v3/index", 1280)) {
                    assertEquals(!osDark, page.evaluate("document.documentElement.classList.contains('dark')"),
                            "OS=" + os + " でも保存された状態が優先される");
                    assertColor(osDark ? SLATE_50 : SLATE_900, color(page, "body", "backgroundColor"),
                            "OS=" + os + " の body 背景");
                    page.locator(TOGGLE).click();
                    page.waitForTimeout(500);
                    assertEquals(osDark, page.evaluate("document.documentElement.classList.contains('dark')"),
                            "OS=" + os + " でも切替ボタンで OS と同じ状態にできる");
                    assertColor(osDark ? SLATE_900 : SLATE_50, color(page, "body", "backgroundColor"),
                            "OS=" + os + " で切り替えた後の body 背景");
                }
            }
        }
    }

    @Test
    @DisplayName("角丸・影・border 色・背景色（ライト）")
    void radiusShadowBorderLight() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, false)) {
            try (Page page = open(ctx, "/v3/index", 1280)) {
                assertEquals("6px", style(page, TOGGLE, "borderRadius"));
                final String card = "section.rounded-2xl.shadow-xs";
                assertEquals("16px", style(page, card, "borderRadius"));
                assertOuterShadow(style(page, card, "boxShadow"));
                assertEquals("1px", style(page, card, "borderTopWidth"));
                assertColor(SLATE_200, color(page, card, "borderTopColor"), "カードの枠線");
                assertColor(WHITE, color(page, card, "backgroundColor"), "カードの背景");
            }
            try (Page page = open(ctx, "/v3/edinet-list", 1280)) {
                final String button = "button.w-full.rounded-sm.border-slate-300";
                assertEquals("4px", style(page, button, "borderRadius"));
                assertColor(SLATE_300, color(page, button, "borderTopColor"), "ボタンの枠線");
                assertColor(WHITE, color(page, button, "backgroundColor"), "ボタンの背景");
            }
            try (Page page = open(ctx, "/v3/analysis", 1280)) {
                final String alert = "section.border-amber-200";
                assertEquals("12px", style(page, alert, "borderRadius"));
                assertColor(AMBER_200, color(page, alert, "borderTopColor"), "警告帯の枠線");
                final String panel = "section.overflow-hidden.rounded-xl.shadow-xs";
                assertEquals("12px", style(page, panel, "borderRadius"));
                assertOuterShadow(style(page, panel, "boxShadow"));
            }
            try (Page page = open(ctx, "/v3/index", 390)) {
                final String fab = "button.rounded-full.shadow-lg";
                // rounded-full は十分に大きい値（Tailwind 4 は 3.35544e+07px になる）
                assertTrue(Double.parseDouble(style(page, fab, "borderRadius").replace("px", "")) >= 9999,
                        "rounded-full の角丸 " + style(page, fab, "borderRadius"));
                assertOuterShadow(style(page, fab, "boxShadow"));
            }
        }
    }

    @Test
    @DisplayName("border 色・半透明色（ダーク）")
    void borderColorDark() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, true)) {
            try (Page page = open(ctx, "/v3/index", 1280)) {
                final String card = "section.rounded-2xl.shadow-xs";
                assertColor(SLATE_700, color(page, card, "borderTopColor"), "カードの枠線");
                assertColor(SLATE_800, color(page, card, "backgroundColor"), "カードの背景");
            }
            try (Page page = open(ctx, "/v3/edinet-list", 1280)) {
                final String button = "button.w-full.rounded-sm.border-slate-300";
                assertColor(SLATE_600, color(page, button, "borderTopColor"), "ボタンの枠線");
                assertColor(SLATE_800, color(page, button, "backgroundColor"), "ボタンの背景");
            }
            try (Page page = open(ctx, "/v3/analysis", 1280)) {
                final String alert = "section.border-amber-200";
                assertTranslucent(page, alert, "borderTopColor", AMBER_500, 0.4, "警告帯の枠線");
                assertTranslucent(page, alert, "backgroundColor", AMBER_500, 0.1, "警告帯の背景");
            }
        }
    }

    @Test
    @DisplayName("ライトのフォーム部品は focus で枠線が青くなり、リングが付く")
    void formControlFocusLight() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, false);
             Page page = open(ctx, "/v3/index", 1280)) {
            assertColor(SLATE_300, color(page, SEARCH_INPUT, "borderTopColor"), "focus 前の枠線");
            page.locator(SEARCH_INPUT).first().focus();
            page.waitForTimeout(300);
            assertColor(BLUE_600, color(page, SEARCH_INPUT, "borderTopColor"), "focus 時の枠線");
            assertRing(page, BLUE_600, WHITE);
        }
    }

    @Test
    @DisplayName("ダークのフォーム部品は focus で枠線を変えず、背景に対し 3:1 以上のリングが付く")
    void formControlFocusDark() {
        try (BrowserContext ctx = ScreenshotSupport.newContext(browser, true);
             Page page = open(ctx, "/v3/index", 1280)) {
            page.locator(SEARCH_INPUT).first().focus();
            page.waitForTimeout(300);
            assertColor(SLATE_600, color(page, SEARCH_INPUT, "borderTopColor"), "focus 時の枠線");
            assertRing(page, BLUE_400, SLATE_900);
        }
    }

    /** 外側に落ちる影（inset でなく、透明でなく、ずれかぼかしのある層）が 1 層以上あること。 */
    private static void assertOuterShadow(final String boxShadow) {
        assertFalse("none".equals(boxShadow), "box-shadow がない");
        final Matcher layer = SHADOW_LAYER.matcher(boxShadow);
        boolean hasOuter = false;
        while (layer.find()) {
            final boolean transparent = layer.group(1).matches(".*, 0\\)$");
            final boolean inset = layer.group(6) != null;
            final boolean visible = Double.parseDouble(layer.group(3)) != 0 || Double.parseDouble(layer.group(4)) != 0;
            hasOuter |= !transparent && !inset && visible;
        }
        assertTrue(hasOuter, "外側の影の層がない: " + boxShadow);
    }

    /** focus 時の 1px のリングが、指定の色で付いていて、背景に対し 3:1 以上のコントラストがあること。 */
    private static void assertRing(final Page page, final Oklch expected, final Oklch background) {
        final String shadow = style(page, SEARCH_INPUT, "boxShadow");
        assertTrue(shadow.contains("0px 0px 0px 1px"), "1px のリングがない: " + shadow);
        final String ring = (String) page.locator(SEARCH_INPUT).first().evaluate(
                "el => getComputedStyle(el).getPropertyValue('--tw-ring-color')");
        final Rgba ringColor = rgba(page, ring);
        assertColor(expected, ringColor, "リングの色");
        final Rgba backgroundColor = Rgba.of(background);
        assertTrue(ringColor.contrastOn(backgroundColor) >= MIN_UI_CONTRAST,
                "リングのコントラスト比 " + ringColor.contrastOn(backgroundColor));
    }

    /** Tailwind の既定パレットの色（oklch）。 */
    private record Oklch(double l, double c, double h) {
        double[] lab() {
            final double rad = Math.toRadians(h);
            return new double[] {l, c * Math.cos(rad), c * Math.sin(rad)};
        }
    }

    /** sRGB（0〜255）と alpha（0〜1）。 */
    private record Rgba(double r, double g, double b, double a) {

        static Rgba of(final Oklch oklch) {
            final double[] lab = oklch.lab();
            final double l = Math.pow(lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2], 3);
            final double m = Math.pow(lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2], 3);
            final double s = Math.pow(lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2], 3);
            final double r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s;
            final double g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s;
            final double b = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s;
            return new Rgba(encode(r), encode(g), encode(b), 1.0);
        }

        private static double encode(final double linear) {
            final double c = Math.max(0.0, Math.min(1.0, linear));
            return 255.0 * (c <= 0.0031308 ? 12.92 * c : 1.055 * Math.pow(c, 1 / 2.4) - 0.055);
        }

        private static double decode(final double channel) {
            final double c = channel / 255.0;
            return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }

        double luminance() {
            return 0.2126 * decode(r) + 0.7152 * decode(g) + 0.0722 * decode(b);
        }

        double[] lab() {
            final double lr = decode(r);
            final double lg = decode(g);
            final double lb = decode(b);
            final double l = Math.cbrt(0.4122214708 * lr + 0.5363325363 * lg + 0.0514459929 * lb);
            final double m = Math.cbrt(0.2119034982 * lr + 0.6806995451 * lg + 0.1073969566 * lb);
            final double s = Math.cbrt(0.0883024619 * lr + 0.2817188376 * lg + 0.6299787005 * lb);
            return new double[] {
                    0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
                    1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
                    0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s};
        }

        /** 期待する oklch との OKLab 上の距離（100 倍）。sRGB の色域外は色域内へ丸めた値と比べる。 */
        double deltaE(final Oklch expected) {
            final double[] x = lab();
            final double[] y = of(expected).lab();
            return 100.0 * Math.sqrt(Math.pow(x[0] - y[0], 2) + Math.pow(x[1] - y[1], 2) + Math.pow(x[2] - y[2], 2));
        }

        double deltaE(final Rgba other) {
            final double[] x = lab();
            final double[] y = other.lab();
            return 100.0 * Math.sqrt(Math.pow(x[0] - y[0], 2) + Math.pow(x[1] - y[1], 2) + Math.pow(x[2] - y[2], 2));
        }

        /** 不透明な背景に重ねたときの WCAG 2.1 のコントラスト比。この色の alpha は背景へ合成してから比べる。 */
        double contrastOn(final Rgba background) {
            final Rgba flat = new Rgba(r * a + background.r * (1 - a), g * a + background.g * (1 - a),
                    b * a + background.b * (1 - a), 1.0);
            final double l1 = Math.max(flat.luminance(), background.luminance());
            final double l2 = Math.min(flat.luminance(), background.luminance());
            return (l1 + 0.05) / (l2 + 0.05);
        }

        @Override
        public String toString() {
            return String.format("rgba(%.0f, %.0f, %.0f, %.2f)", r, g, b, a);
        }
    }
}
