package github.com.ioridazo.fundanalyzer.client.file;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerTransientFileException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerZipLimitException;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FileOperator のテスト。
 */
@DisplayName("FileOperator のテスト")
class FileOperatorTest {

    private FileOperator fileOperator;

    @BeforeEach
    void setUp() {
        fileOperator = new FileOperator();
    }

    @Nested
    @DisplayName("decodeZipFile メソッド")
    class DecodeZipFile {

        @Test
        @DisplayName("単一ファイルのZIP→指定された出力ディレクトリに展開される")
        void decodeZipFile_単一ファイル_出力ディレクトリに展開される(@TempDir final Path tempDir) throws IOException {
            // 入力 ZIP を tempDir/input.zip として作成（FileOperator は ".zip" を末尾に付与する）
            final Path inputBase = tempDir.resolve("input");
            final Path zipFile = tempDir.resolve("input.zip");
            final String entryName = "hello.txt";
            final byte[] content = "こんにちは".getBytes(StandardCharsets.UTF_8);
            createZip(zipFile, List.of(new ZipEntryData(entryName, content)));

            final Path outputDir = tempDir.resolve("output");

            // 実行
            fileOperator.decodeZipFile(inputBase.toFile(), outputDir.toFile());

            // 検証
            final Path extracted = outputDir.resolve(entryName);
            assertTrue(Files.exists(extracted), "展開されたファイルが存在すること");
            assertEquals(
                    new String(content, StandardCharsets.UTF_8),
                    Files.readString(extracted, StandardCharsets.UTF_8)
            );
        }

        @Test
        @DisplayName("複数ファイルのZIP→すべて展開される")
        void decodeZipFile_複数ファイル_すべて展開される(@TempDir final Path tempDir) throws IOException {
            final Path inputBase = tempDir.resolve("multi");
            final Path zipFile = tempDir.resolve("multi.zip");
            final byte[] contentA = "AAA".getBytes(StandardCharsets.UTF_8);
            final byte[] contentB = "BBBB".getBytes(StandardCharsets.UTF_8);
            createZip(zipFile, List.of(
                    new ZipEntryData("a.txt", contentA),
                    new ZipEntryData("b.txt", contentB)
            ));

            final Path outputDir = tempDir.resolve("multi-output");

            fileOperator.decodeZipFile(inputBase.toFile(), outputDir.toFile());

            assertTrue(Files.exists(outputDir.resolve("a.txt")));
            assertTrue(Files.exists(outputDir.resolve("b.txt")));
            assertEquals("AAA", Files.readString(outputDir.resolve("a.txt"), StandardCharsets.UTF_8));
            assertEquals("BBBB", Files.readString(outputDir.resolve("b.txt"), StandardCharsets.UTF_8));
        }

        @Test
        @DisplayName("出力先ディレクトリが存在しない場合→自動的に作成される")
        void decodeZipFile_出力先ディレクトリが存在しない_作成される(@TempDir final Path tempDir) throws IOException {
            final Path inputBase = tempDir.resolve("auto");
            final Path zipFile = tempDir.resolve("auto.zip");
            createZip(zipFile, List.of(new ZipEntryData("x.txt", "X".getBytes(StandardCharsets.UTF_8))));

            final Path outputDir = tempDir.resolve("not-exists-yet");
            assertFalse(Files.exists(outputDir), "事前に出力先が存在しないこと");

            fileOperator.decodeZipFile(inputBase.toFile(), outputDir.toFile());

            assertTrue(Files.isDirectory(outputDir), "実行後に出力先ディレクトリが作成されていること");
            assertTrue(Files.exists(outputDir.resolve("x.txt")));
        }

        @Test
        @DisplayName("入力ZIPが存在しない→IOException が送出される")
        void decodeZipFile_入力ファイル不在_IOException(@TempDir final Path tempDir) {
            final Path inputBase = tempDir.resolve("missing");
            final Path outputDir = tempDir.resolve("output-missing");

            assertThrows(IOException.class, () -> fileOperator.decodeZipFile(inputBase.toFile(), outputDir.toFile()));
        }

        @Test
        @DisplayName("空のZIP→例外なく終了し、出力ディレクトリのみ作成される")
        void decodeZipFile_空ZIP_出力ディレクトリのみ作成(@TempDir final Path tempDir) throws IOException {
            final Path inputBase = tempDir.resolve("empty");
            final Path zipFile = tempDir.resolve("empty.zip");
            createZip(zipFile, List.of());

            final Path outputDir = tempDir.resolve("empty-output");

            assertDoesNotThrow(() -> fileOperator.decodeZipFile(inputBase.toFile(), outputDir.toFile()));

            assertTrue(Files.isDirectory(outputDir));
            try (java.util.stream.Stream<Path> stream = Files.list(outputDir)) {
                assertEquals(0L, stream.count(), "空ZIPの場合は何も展開されないこと");
            }
        }
    }

    @Nested
    @DisplayName("decodeZipFile メソッド（展開の上限）")
    class DecodeZipFileLimits {

        private static final int LIMIT_BYTES = 100;
        private static final int LIMIT_ENTRIES = 3;

        @BeforeEach
        void limits() {
            fileOperator.limitTo(LIMIT_BYTES, LIMIT_ENTRIES);
        }

        @Test
        @DisplayName("総サイズが上限ちょうど→成功する")
        void total_ちょうど_成功(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("z.zip"), List.of(
                    new ZipEntryData("a.bin", new byte[60]), new ZipEntryData("b.bin", new byte[40])));

            fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile());

            assertEquals(60, Files.size(tempDir.resolve("out/a.bin")));
            assertEquals(40, Files.size(tempDir.resolve("out/b.bin")));
        }

        @Test
        @DisplayName("総サイズが 1 バイト超過→上限の例外で失敗し、一時物も展開先も残らない")
        void total_超過_失敗(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("z.zip"), List.of(
                    new ZipEntryData("a.bin", new byte[60]), new ZipEntryData("b.bin", new byte[41])));

            final IOException e = assertThrows(FundanalyzerZipLimitException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile()));

            assertFalse(e instanceof FundanalyzerTransientFileException);
            assertTrue(e.getMessage().contains(String.valueOf(LIMIT_BYTES)), "上限値を含むこと");
            assertFalse(Files.exists(tempDir.resolve("out")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("単一エントリで 1 バイト超過→失敗する")
        void total_単一エントリ超過_失敗(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("z.zip"), List.of(new ZipEntryData("a.bin", new byte[101])));

            assertThrows(FundanalyzerZipLimitException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile()));
        }

        @Test
        @DisplayName("エントリ数が上限ちょうど→成功する（ディレクトリも数える）")
        void entries_ちょうど_成功(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("z.zip"), List.of(
                    new ZipEntryData("d/", new byte[0]),
                    new ZipEntryData("d/a.txt", new byte[1]),
                    new ZipEntryData("d/b.txt", new byte[1])));

            fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile());

            assertTrue(Files.exists(tempDir.resolve("out/d/b.txt")));
        }

        @Test
        @DisplayName("ディレクトリだけでエントリ数が上限を超える→失敗する")
        void entries_ディレクトリ超過_失敗(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("z.zip"), List.of(
                    new ZipEntryData("d1/", new byte[0]), new ZipEntryData("d2/", new byte[0]),
                    new ZipEntryData("d3/", new byte[0]), new ZipEntryData("d4/", new byte[0])));

            final IOException e = assertThrows(FundanalyzerZipLimitException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile()));

            assertTrue(e.getMessage().contains(String.valueOf(LIMIT_ENTRIES)), "上限値を含むこと");
            assertFalse(Files.exists(tempDir.resolve("out")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("展開の途中で超過→既存の展開先の中身が変わらず、一時物も残らない")
        void 途中で超過_既存は変わらない(@TempDir final Path tempDir) throws IOException {
            final Path out = tempDir.resolve("out");
            Files.createDirectories(out.resolve("sub"));
            Files.writeString(out.resolve("same.txt"), "old");
            Files.writeString(out.resolve("sub/keep.txt"), "keep");
            createZip(tempDir.resolve("z.zip"), List.of(
                    new ZipEntryData("same.txt", new byte[50]), new ZipEntryData("big.bin", new byte[80])));

            assertThrows(FundanalyzerZipLimitException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), out.toFile()));

            assertEquals("old", Files.readString(out.resolve("same.txt")));
            assertEquals("keep", Files.readString(out.resolve("sub/keep.txt")));
            assertFalse(Files.exists(out.resolve("big.bin")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("宣言サイズが不明(-1)のエントリでも、実際に読んだ量で判定される")
        void 宣言サイズ不明_実測で判定(@TempDir final Path tempDir) throws IOException {
            createStreamedZip(tempDir.resolve("z.zip"), 101);

            assertThrows(FundanalyzerZipLimitException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile()));
        }

        @Test
        @DisplayName("宣言サイズが不明(-1)でも、上限ちょうどなら成功する")
        void 宣言サイズ不明_ちょうど_成功(@TempDir final Path tempDir) throws IOException {
            createStreamedZip(tempDir.resolve("z.zip"), 100);

            fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile());

            assertEquals(100, Files.size(tempDir.resolve("out/s.bin")));
        }

        @Test
        @DisplayName("宣言サイズを小さく偽っていても、実際に読んだ量で判定される")
        void 宣言サイズが偽り_実測で判定(@TempDir final Path tempDir) throws IOException {
            final Path zip = tempDir.resolve("z.zip");
            createStreamedZip(zip, 101);
            // ローカルヘッダの非圧縮サイズ(オフセット22)を 1 に書き換え、データ記述子なしの偽装に近づける
            final byte[] bytes = Files.readAllBytes(zip);
            bytes[22] = 1;
            bytes[23] = 0;
            bytes[24] = 0;
            bytes[25] = 0;
            Files.write(zip, bytes);

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile()));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("設定値を変えると上限が変わる")
        void 設定値を変える(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("z.zip"), List.of(new ZipEntryData("a.bin", new byte[101])));
            fileOperator.limitTo(101, LIMIT_ENTRIES);

            fileOperator.decodeZipFile(tempDir.resolve("z").toFile(), tempDir.resolve("out").toFile());

            assertEquals(101, Files.size(tempDir.resolve("out/a.bin")));
        }
    }

    @Nested
    @DisplayName("展開の上限の設定")
    class DecodeLimitConfiguration {

        private ConfigurableEnvironment environment(final String... resources) {
            final ConfigurableEnvironment env = new StandardEnvironment();
            env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            try {
                // 後に渡したものが優先（プロファイル個別が共通を上書きする順）
                for (final String resource : resources) {
                    for (final var source : new YamlPropertySourceLoader()
                            .load(resource, new ClassPathResource(resource))) {
                        env.getPropertySources().addFirst(source);
                    }
                }
            } catch (final IOException e) {
                throw new IllegalStateException(e);
            }
            return env;
        }

        @Test
        @DisplayName("共通設定の既定値は 500MB と 10,000 件")
        void 既定値() {
            final ConfigurableEnvironment env = environment("application.yml");
            assertEquals(524_288_000L,
                    env.getProperty("app.config.scraping.decode-limit.max-total-bytes", Long.class));
            assertEquals(10_000,
                    env.getProperty("app.config.scraping.decode-limit.max-entries", Integer.class));
        }

        @Test
        @DisplayName("prod でも既定値が効き、FileOperator に注入される")
        void prodでも効く() throws ReflectiveOperationException {
            final ConfigurableEnvironment env = environment("application.yml", "application-prod.yml");
            try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
                context.setEnvironment(env);
                context.register(FileOperator.class);
                context.refresh();
                final FileOperator bean = context.getBean(FileOperator.class);
                final var field = FileOperator.class.getDeclaredField("maxTotalBytes");
                field.setAccessible(true);
                assertEquals(524_288_000L, field.get(bean));
                final var entries = FileOperator.class.getDeclaredField("maxEntries");
                entries.setAccessible(true);
                assertEquals(10_000, entries.get(bean));
            }
        }
    }

    @Nested
    @DisplayName("decodeZipFile メソッド（展開先の外へ出るエントリ）")
    class DecodeZipFileEntryNames {

        @Test
        @DisplayName("日本語名・サブディレクトリを含むZIP→従来どおり展開される")
        void decodeZipFile_日本語名とサブディレクトリ_展開される(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("jp.zip"), List.of(
                    new ZipEntryData("XBRL/PublicDoc/報告書.xbrl", "本文".getBytes(StandardCharsets.UTF_8)),
                    new ZipEntryData("XBRL/AuditDoc/監査.xbrl", "監査".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("jp-output");

            fileOperator.decodeZipFile(tempDir.resolve("jp").toFile(), outputDir.toFile());

            assertEquals("本文", Files.readString(outputDir.resolve("XBRL/PublicDoc/報告書.xbrl"), StandardCharsets.UTF_8));
            assertEquals("監査", Files.readString(outputDir.resolve("XBRL/AuditDoc/監査.xbrl"), StandardCharsets.UTF_8));
        }

        @Test
        @DisplayName("展開先の外へ出る相対パスのエントリ→IOException となり、外にファイルが作られず、展開先も残らない")
        void decodeZipFile_親ディレクトリへ出るエントリ_拒否される(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("slip.zip"), List.of(
                    new ZipEntryData("ok.txt", "ok".getBytes(StandardCharsets.UTF_8)),
                    new ZipEntryData("../evil.txt", "evil".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("work").resolve("slip-output");

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("slip").toFile(), outputDir.toFile()));

            assertFalse(Files.exists(outputDir.getParent().resolve("evil.txt")), "展開先の外に書き出されないこと");
            assertFalse(Files.exists(tempDir.resolve("evil.txt")));
            assertFalse(Files.exists(outputDir), "拒否した場合に展開先ディレクトリが残らないこと");
        }

        @Test
        @DisplayName("絶対パスのエントリ→IOException となり、指すパスに書き出されない")
        void decodeZipFile_絶対パスのエントリ_拒否される(@TempDir final Path tempDir) throws IOException {
            final Path absoluteTarget = tempDir.resolve("absolute-target.txt");
            createZip(tempDir.resolve("abs.zip"), List.of(
                    new ZipEntryData(absoluteTarget.toString(), "evil".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("abs-output");

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("abs").toFile(), outputDir.toFile()));

            assertFalse(Files.exists(absoluteTarget));
            assertFalse(Files.exists(outputDir));
        }

        @Test
        @DisplayName("ドライブ文字つきのエントリ→IOException となる")
        void decodeZipFile_ドライブ文字のエントリ_拒否される(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("drive.zip"), List.of(
                    new ZipEntryData("C:\\evil\\x.txt", "evil".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("drive-output");

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("drive").toFile(), outputDir.toFile()));

            assertFalse(Files.exists(outputDir));
        }

        @Test
        @DisplayName("バックスラッシュ区切りで展開先の外へ出るエントリ→IOException となる")
        void decodeZipFile_バックスラッシュで親へ出るエントリ_拒否される(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("bs.zip"), List.of(
                    new ZipEntryData("..\\evil.txt", "evil".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("work").resolve("bs-output");

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("bs").toFile(), outputDir.toFile()));

            assertFalse(Files.exists(outputDir.getParent().resolve("evil.txt")));
            assertFalse(Files.exists(outputDir));
        }

        @Test
        @DisplayName("正規化すると展開先の配下に収まるエントリ（a/../b.txt）→展開される")
        void decodeZipFile_正規化すると配下に収まるエントリ_展開される(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("inside.zip"), List.of(
                    new ZipEntryData("a/../b.txt", "B".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("inside-output");

            fileOperator.decodeZipFile(tempDir.resolve("inside").toFile(), outputDir.toFile());

            assertEquals("B", Files.readString(outputDir.resolve("b.txt"), StandardCharsets.UTF_8));
        }

        @Test
        @DisplayName("ディレクトリエントリを含むZIP→ディレクトリとして作成され、配下のファイルも展開される")
        void decodeZipFile_ディレクトリエントリ_展開される(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("dir.zip"), List.of(
                    new ZipEntryData("sub/", new byte[0]),
                    new ZipEntryData("sub/c.txt", "C".getBytes(StandardCharsets.UTF_8))
            ));
            final Path outputDir = tempDir.resolve("dir-output");

            fileOperator.decodeZipFile(tempDir.resolve("dir").toFile(), outputDir.toFile());

            assertTrue(Files.isDirectory(outputDir.resolve("sub")));
            assertEquals("C", Files.readString(outputDir.resolve("sub/c.txt"), StandardCharsets.UTF_8));
        }
    }

    @Nested
    @DisplayName("decodeZipFile メソッド（一時ディレクトリ）")
    class DecodeZipFileAtomic {

        @Test
        @DisplayName("途中で切れた zip→IOException となり、最終名も一時ディレクトリも残らない")
        void decodeZipFile_壊れたzip_何も残らない(@TempDir final Path tempDir) throws IOException {
            final byte[] random = new byte[256 * 1024];
            new java.util.Random(1).nextBytes(random);
            createZip(tempDir.resolve("broken.zip"), List.of(
                    new ZipEntryData("first.txt", "1".getBytes(StandardCharsets.UTF_8)),
                    new ZipEntryData("big.bin", random)));
            final byte[] whole = Files.readAllBytes(tempDir.resolve("broken.zip"));
            Files.write(tempDir.resolve("broken.zip"), java.util.Arrays.copyOf(whole, whole.length / 2));
            final Path outputDir = tempDir.resolve("broken-output");

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("broken").toFile(), outputDir.toFile()));

            assertFalse(Files.exists(outputDir), "部分展開が最終名で残らないこと");
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("完全な zip→最終名に展開され、一時ディレクトリは残らない")
        void decodeZipFile_完全なzip_一時ディレクトリが残らない(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("ok.zip"), List.of(new ZipEntryData("a.txt", "A".getBytes(StandardCharsets.UTF_8))));
            final Path outputDir = tempDir.resolve("ok-output");

            fileOperator.decodeZipFile(tempDir.resolve("ok").toFile(), outputDir.toFile());

            assertEquals("A", Files.readString(outputDir.resolve("a.txt"), StandardCharsets.UTF_8));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("古い一時ディレクトリが残っていても内容は混ざらず、既存の展開先のファイルには触れない")
        void decodeZipFile_古い一時ディレクトリ_混ざらない(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("re.zip"), List.of(new ZipEntryData("new.txt", "N".getBytes(StandardCharsets.UTF_8))));
            final Path outputDir = tempDir.resolve("re-output");
            Files.createDirectories(outputDir);
            Files.writeString(outputDir.resolve("stale.txt"), "stale");
            // 固定名の古い一時ディレクトリ（この処理は同名を使わない）
            Files.createDirectories(tempDir.resolve("re-output.tmp"));
            Files.writeString(tempDir.resolve("re-output.tmp").resolve("junk.txt"), "junk");

            fileOperator.decodeZipFile(tempDir.resolve("re").toFile(), outputDir.toFile());

            assertTrue(Files.exists(outputDir.resolve("new.txt")));
            assertTrue(Files.exists(outputDir.resolve("stale.txt")), "zip に含まれない既存のファイルは残ること");
            assertFalse(Files.exists(outputDir.resolve("junk.txt")));
            assertTrue(Files.exists(tempDir.resolve("re-output.tmp/junk.txt")), "同名の既存ディレクトリには触れないこと");
            assertNoTemp(tempDir);
        }
    }

    @Nested
    @DisplayName("decodeZipFile メソッド（既存の展開先がある場合）")
    class DecodeZipFileIntoExisting {

        @Test
        @DisplayName("企業一覧の経路（展開先の配下に入力の zip がある）→zip 配下が残り、展開結果が加わる")
        void decodeZipFile_企業一覧の経路_入力のzipが残る(@TempDir final Path tempDir) throws IOException {
            final Path company = tempDir.resolve("company");
            final Path zipDir = company.resolve("zip");
            Files.createDirectories(zipDir);
            createZip(zipDir.resolve("EdinetcodeDlInfo.zip"),
                    List.of(new ZipEntryData("EdinetcodeDlInfo.csv", "csv".getBytes(StandardCharsets.UTF_8))));
            Files.writeString(zipDir.resolve("other.txt"), "keep");
            Files.writeString(company.resolve("EdinetcodeDlInfo.csv"), "old");

            fileOperator.decodeZipFile(zipDir.resolve("EdinetcodeDlInfo").toFile(), company.toFile());

            assertTrue(Files.exists(zipDir.resolve("EdinetcodeDlInfo.zip")), "入力の zip が残ること");
            assertEquals("keep", Files.readString(zipDir.resolve("other.txt")));
            assertEquals("csv", Files.readString(company.resolve("EdinetcodeDlInfo.csv")), "同名は新しい内容に置き換わること");
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("展開先の既存のサブディレクトリ・ファイル→展開した zip に含まれないものには触れない")
        void decodeZipFile_既存のサブディレクトリ_残る(@TempDir final Path tempDir) throws IOException {
            final Path out = tempDir.resolve("out");
            Files.createDirectories(out.resolve("sub/deep"));
            Files.writeString(out.resolve("sub/deep/f.txt"), "f");
            Files.writeString(out.resolve("user.txt"), "u");
            Files.writeString(out.resolve("same.txt"), "old");
            createZip(tempDir.resolve("in.zip"), List.of(
                    new ZipEntryData("same.txt", "new".getBytes(StandardCharsets.UTF_8)),
                    new ZipEntryData("sub/added.txt", "a".getBytes(StandardCharsets.UTF_8))));

            fileOperator.decodeZipFile(tempDir.resolve("in").toFile(), out.toFile());

            assertEquals("f", Files.readString(out.resolve("sub/deep/f.txt")));
            assertEquals("u", Files.readString(out.resolve("user.txt")));
            assertEquals("new", Files.readString(out.resolve("same.txt")));
            assertEquals("a", Files.readString(out.resolve("sub/added.txt")));
        }

        @Test
        @DisplayName("展開に失敗したとき→既存の展開先の中身が変わらず、一時ディレクトリも残らない")
        void decodeZipFile_展開に失敗_既存は変わらない(@TempDir final Path tempDir) throws IOException {
            final Path out = tempDir.resolve("out");
            Files.createDirectories(out.resolve("zip"));
            Files.writeString(out.resolve("zip/in.zip.keep"), "keep");
            Files.writeString(out.resolve("same.txt"), "old");
            createZip(tempDir.resolve("bad.zip"), List.of(
                    new ZipEntryData("same.txt", "new".getBytes(StandardCharsets.UTF_8)),
                    new ZipEntryData("../evil.txt", "evil".getBytes(StandardCharsets.UTF_8))));

            assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("bad").toFile(), out.toFile()));

            assertEquals("old", Files.readString(out.resolve("same.txt")));
            assertEquals("keep", Files.readString(out.resolve("zip/in.zip.keep")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("一時ディレクトリは展開先の配下に作られない")
        void decodeZipFile_一時ディレクトリは展開先の外(@TempDir final Path tempDir) throws IOException {
            final Path out = tempDir.resolve("out");
            createZip(tempDir.resolve("in.zip"),
                    List.of(new ZipEntryData("a.txt", "a".getBytes(StandardCharsets.UTF_8))));
            final java.util.List<Path> seen = new java.util.ArrayList<>();
            final FileOperator spy = new FileOperator() {
                @Override
                void atomicMove(final Path source, final Path target) throws IOException {
                    seen.add(source);
                    super.atomicMove(source, target);
                }
            };

            spy.decodeZipFile(tempDir.resolve("in").toFile(), out.toFile());

            assertEquals(1, seen.size());
            assertFalse(seen.get(0).startsWith(out), "一時ディレクトリが展開先の配下にないこと");
            assertTrue(seen.get(0).getFileName().toString().matches("out\\.\\d+\\.tmp"),
                    "一時ディレクトリの名前が一意であること: " + seen.get(0).getFileName());
        }
    }

    @Nested
    @DisplayName("decodeZipFile メソッド（移動の失敗）")
    class DecodeZipFileMoveFailure {

        private FileOperator failing(final boolean atomic, final boolean plain, final boolean file, final boolean copy) {
            final FileOperator operator = new FileOperator() {
                @Override
                void atomicMove(final Path source, final Path target) throws IOException {
                    if (atomic) {
                        throw new java.nio.file.AtomicMoveNotSupportedException(
                                source.toString(), target.toString(), "test");
                    }
                    super.atomicMove(source, target);
                }

                @Override
                void plainMove(final Path source, final Path target) throws IOException {
                    if (plain) {
                        throw new java.nio.file.AccessDeniedException(source.toString());
                    }
                    super.plainMove(source, target);
                }

                @Override
                void moveFile(final Path source, final Path target) throws IOException {
                    if (file) {
                        throw new java.nio.file.AccessDeniedException(source.toString());
                    }
                    super.moveFile(source, target);
                }

                @Override
                void copyFile(final Path source, final Path target) throws IOException {
                    if (copy) {
                        throw new java.nio.file.AccessDeniedException(source.toString());
                    }
                    super.copyFile(source, target);
                }
            };
            operator.moveRetryIntervalMillis = 0;
            return operator;
        }

        private Path zipWithOneFile(final Path tempDir) throws IOException {
            createZip(tempDir.resolve("in.zip"),
                    List.of(new ZipEntryData("a.txt", "a".getBytes(StandardCharsets.UTF_8))));
            return tempDir.resolve("in");
        }

        @Test
        @DisplayName("アトミックな移動が使えない→通常の移動で完了し、一時ディレクトリが残らない")
        void decodeZipFile_アトミック移動不可_通常移動(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");

            failing(true, false, false, false).decodeZipFile(in.toFile(), out.toFile());

            assertEquals("a", Files.readString(out.resolve("a.txt")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("ディレクトリの移動がすべて失敗→ファイル単位で移して完了し、一時ディレクトリが残らない")
        void decodeZipFile_ディレクトリ移動不可_ファイル単位(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");

            failing(true, true, false, false).decodeZipFile(in.toFile(), out.toFile());

            assertEquals("a", Files.readString(out.resolve("a.txt")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("移動がすべて失敗→IOException となり、展開先も一時ディレクトリも残らない")
        void decodeZipFile_移動がすべて失敗_何も残らない(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");

            assertThrows(IOException.class,
                    () -> failing(true, true, true, true).decodeZipFile(in.toFile(), out.toFile()));

            assertFalse(Files.exists(out));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("移動が AccessDeniedException で一時的に失敗してもやり直して完了する")
        void decodeZipFile_一時的なアクセス拒否_やり直して完了(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");
            final int[] calls = {0};
            final FileOperator operator = new FileOperator() {
                @Override
                void atomicMove(final Path source, final Path target) throws IOException {
                    if (calls[0]++ < 2) {
                        throw new java.nio.file.AccessDeniedException(source.toString());
                    }
                    super.atomicMove(source, target);
                }
            };
            operator.moveRetryIntervalMillis = 0;

            operator.decodeZipFile(in.toFile(), out.toFile());

            assertEquals(3, calls[0]);
            assertEquals("a", Files.readString(out.resolve("a.txt")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("移動が失敗し続けると、解凍の ERROR とは区別できる一時的な失敗として投げる")
        void decodeZipFile_移動が失敗し続ける_一時的な失敗(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");
            final FileOperator operator = failing(true, true, true, true);
            operator.moveRetryIntervalMillis = 0;

            assertThrows(github.com.ioridazo.fundanalyzer.exception.FundanalyzerTransientFileException.class,
                    () -> operator.decodeZipFile(in.toFile(), out.toFile()));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("壊れた zip は一時的な失敗ではなく通常の IOException")
        void decodeZipFile_壊れたzip_一時的な失敗ではない(@TempDir final Path tempDir) throws IOException {
            final byte[] random = new byte[256 * 1024];
            new java.util.Random(2).nextBytes(random);
            createZip(tempDir.resolve("bad.zip"), List.of(new ZipEntryData("big.bin", random)));
            final byte[] whole = Files.readAllBytes(tempDir.resolve("bad.zip"));
            Files.write(tempDir.resolve("bad.zip"), java.util.Arrays.copyOf(whole, whole.length / 2));

            final IOException e = assertThrows(IOException.class,
                    () -> fileOperator.decodeZipFile(tempDir.resolve("bad").toFile(), tempDir.resolve("o").toFile()));

            assertFalse(e instanceof github.com.ioridazo.fundanalyzer.exception.FundanalyzerTransientFileException);
        }

        @Test
        @DisplayName("ファイルの移動が失敗してもコピーで完了し、一時ディレクトリが残らない")
        void decodeZipFile_ファイル移動不可_コピーで完了(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");
            Files.createDirectories(out);
            Files.writeString(out.resolve("keep.txt"), "keep");

            failing(false, false, true, false).decodeZipFile(in.toFile(), out.toFile());

            assertEquals("keep", Files.readString(out.resolve("keep.txt")));
            assertEquals("a", Files.readString(out.resolve("a.txt")));
            assertNoTemp(tempDir);
        }

        @Test
        @DisplayName("既存の展開先への移動がコピーも含めて失敗→IOException となり、既存は残り、一時ディレクトリは残らない")
        void decodeZipFile_既存への移動が失敗_一時物が残らない(@TempDir final Path tempDir) throws IOException {
            final Path in = zipWithOneFile(tempDir);
            final Path out = tempDir.resolve("out");
            Files.createDirectories(out);
            Files.writeString(out.resolve("keep.txt"), "keep");

            assertThrows(IOException.class,
                    () -> failing(false, false, true, true).decodeZipFile(in.toFile(), out.toFile()));

            assertEquals("keep", Files.readString(out.resolve("keep.txt")));
            assertNoTemp(tempDir);
        }
    }

    @Nested
    @DisplayName("removeTemporaryFiles メソッド")
    class RemoveTemporaryFiles {

        @Test
        @DisplayName("*.zip.part と *.tmp ディレクトリだけを削除し、最終名のファイル・ディレクトリは残す")
        void removeTemporaryFiles_一時物だけ削除(@TempDir final Path tempDir) throws IOException {
            final Path edinet = tempDir.resolve("edinet/2026/NOVEMBER/2026-11-27");
            final Path decode = tempDir.resolve("decode/2026/NOVEMBER/2026-11-27");
            Files.createDirectories(edinet);
            Files.createDirectories(decode.resolve("S100AAAA.123456.tmp"));
            Files.writeString(decode.resolve("S100AAAA.123456.tmp").resolve("x.xbrl"), "x");
            Files.createDirectories(decode.resolve("S100BBBB"));
            Files.writeString(decode.resolve("S100BBBB").resolve("y.xbrl"), "y");
            Files.writeString(edinet.resolve("S100AAAA.zip.123456.part"), "partial");
            Files.createDirectories(decode.resolve("S100CCCC.tmp"));
            Files.writeString(edinet.resolve("S100CCCC.zip.part"), "u");
            Files.writeString(edinet.resolve("S100BBBB.zip"), "complete");

            ageAll(tempDir);

            fileOperator.removeTemporaryFiles(tempDir.resolve("edinet"), tempDir.resolve("decode"));

            assertFalse(Files.exists(edinet.resolve("S100AAAA.zip.123456.part")));
            assertFalse(Files.exists(decode.resolve("S100AAAA.123456.tmp")));
            assertTrue(Files.exists(decode.resolve("S100CCCC.tmp")), "固定名は対象外");
            assertTrue(Files.exists(edinet.resolve("S100CCCC.zip.part")), "固定名は対象外");
            assertTrue(Files.exists(edinet.resolve("S100BBBB.zip")));
            assertTrue(Files.exists(decode.resolve("S100BBBB").resolve("y.xbrl")));
        }

        @Test
        @DisplayName("この処理が作る名前と位置に当たらないファイル・ディレクトリは削除しない")
        void removeTemporaryFiles_対象外の名前は残す(@TempDir final Path tempDir) throws IOException {
            final Path edinet = tempDir.resolve("edinet");
            final Path decode = tempDir.resolve("decode");
            final Path day = decode.resolve("2026/NOVEMBER/2026-11-27");
            final Path edinetDay = edinet.resolve("2026/NOVEMBER/2026-11-27");
            Files.createDirectories(day);
            Files.createDirectories(edinetDay);
            // 日付のディレクトリ直下ではない位置
            Files.createDirectories(decode.resolve("company.tmp"));
            Files.writeString(decode.resolve("company.tmp/u.txt"), "u");
            Files.createDirectories(decode.resolve("2026/user.tmp"));
            Files.writeString(edinet.resolve("user.zip.part"), "u");
            Files.writeString(edinet.resolve("2026/user.zip.part"), "u");
            // 位置は合うが、ファイルとディレクトリが逆・別の接尾辞
            Files.writeString(day.resolve("file.tmp"), "u");
            Files.createDirectories(edinetDay.resolve("dir.zip.part"));
            Files.writeString(edinetDay.resolve("memo.part"), "u");
            Files.writeString(edinetDay.resolve("memo.txt"), "u");

            ageAll(tempDir);

            fileOperator.removeTemporaryFiles(edinet, decode);

            assertTrue(Files.exists(decode.resolve("company.tmp/u.txt")));
            assertTrue(Files.exists(decode.resolve("2026/user.tmp")));
            assertTrue(Files.exists(edinet.resolve("user.zip.part")));
            assertTrue(Files.exists(edinet.resolve("2026/user.zip.part")));
            assertTrue(Files.exists(day.resolve("file.tmp")));
            assertTrue(Files.isDirectory(edinetDay.resolve("dir.zip.part")));
            assertTrue(Files.exists(edinetDay.resolve("memo.part")));
            assertTrue(Files.exists(edinetDay.resolve("memo.txt")));
        }

        @Test
        @DisplayName("1 件の削除に失敗しても、残りの一時物は削除される")
        void removeTemporaryFiles_1件の失敗で止まらない(@TempDir final Path tempDir) throws IOException {
            final Path edinetDay = tempDir.resolve("edinet/2026/NOVEMBER/2026-11-27");
            final Path decodeDay = tempDir.resolve("decode/2026/NOVEMBER/2026-11-27");
            Files.createDirectories(edinetDay);
            Files.createDirectories(decodeDay.resolve("S100AAAA.1.tmp"));
            Files.createDirectories(decodeDay.resolve("S100BBBB.2.tmp"));
            for (final String n : List.of("S100AAAA.zip.1.part", "S100BBBB.zip.2.part", "S100CCCC.zip.3.part")) {
                Files.writeString(edinetDay.resolve(n), "x");
            }
            final FileOperator operator = new FileOperator() {
                @Override
                void deleteTemporary(final Path path) throws IOException {
                    if (path.getFileName().toString().startsWith("S100AAAA")) {
                        throw new java.nio.file.AccessDeniedException(path.toString());
                    }
                    super.deleteTemporary(path);
                }
            };

            ageAll(tempDir);

            assertDoesNotThrow(() -> operator.removeTemporaryFiles(tempDir.resolve("edinet"), tempDir.resolve("decode")));

            assertTrue(Files.exists(edinetDay.resolve("S100AAAA.zip.1.part")), "失敗した 1 件は残る");
            assertFalse(Files.exists(edinetDay.resolve("S100BBBB.zip.2.part")));
            assertFalse(Files.exists(edinetDay.resolve("S100CCCC.zip.3.part")));
            assertTrue(Files.exists(decodeDay.resolve("S100AAAA.1.tmp")));
            assertFalse(Files.exists(decodeDay.resolve("S100BBBB.2.tmp")));
        }

        @Test
        @DisplayName("対象のディレクトリが存在しない→例外なく終了する")
        void removeTemporaryFiles_ディレクトリ不在(@TempDir final Path tempDir) {
            assertDoesNotThrow(() -> fileOperator.removeTemporaryFiles(tempDir.resolve("none1"), tempDir.resolve("none2")));
        }

        @Test
        @DisplayName("最終更新が起動時刻より新しい一時物は削除せず、古い一時物だけを削除する")
        void removeTemporaryFiles_起動後の一時物は残す(@TempDir final Path tempDir) throws IOException {
            final Path edinetDay = tempDir.resolve("edinet/2026/NOVEMBER/2026-11-27");
            final Path decodeDay = tempDir.resolve("decode/2026/NOVEMBER/2026-11-27");
            Files.createDirectories(edinetDay);
            Files.createDirectories(decodeDay.resolve("OLD.1.tmp"));
            Files.createDirectories(decodeDay.resolve("NEW.2.tmp"));
            Files.writeString(decodeDay.resolve("NEW.2.tmp/x.xbrl"), "x");
            Files.writeString(edinetDay.resolve("OLD.zip.1.part"), "x");
            Files.writeString(edinetDay.resolve("NEW.zip.2.part"), "x");
            final FileTime old = FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS));
            Files.setLastModifiedTime(decodeDay.resolve("OLD.1.tmp"), old);
            Files.setLastModifiedTime(edinetDay.resolve("OLD.zip.1.part"), old);

            fileOperator.removeTemporaryFiles(tempDir.resolve("edinet"), tempDir.resolve("decode"));

            assertFalse(Files.exists(decodeDay.resolve("OLD.1.tmp")));
            assertFalse(Files.exists(edinetDay.resolve("OLD.zip.1.part")));
            assertTrue(Files.exists(decodeDay.resolve("NEW.2.tmp/x.xbrl")));
            assertTrue(Files.exists(edinetDay.resolve("NEW.zip.2.part")));
        }

        // 一時物の最終更新を、このテストで作る FileOperator の生成より前にする
        private void ageAll(final Path root) throws IOException {
            final FileTime old = FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS));
            try (Stream<Path> walk = Files.walk(root)) {
                for (final Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.setLastModifiedTime(p, old);
                }
            }
        }
    }

    @Nested
    @DisplayName("removeTemporaryFiles（起動イベントのリスナー）")
    class RemoveTemporaryFilesListener {

        private static final int AWAIT_SECONDS = 10;

        // 掃除の本体を、解放するまで止めておける FileOperator
        private final class Blockable extends FileOperator {
            final CountDownLatch started = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            final CountDownLatch finished = new CountDownLatch(1);

            @Override
            void removeTemporaryFiles(final Path edinetRoot, final Path decodeRoot) throws IOException {
                started.countDown();
                try {
                    release.await(AWAIT_SECONDS, TimeUnit.SECONDS);
                    super.removeTemporaryFiles(edinetRoot, decodeRoot);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    finished.countDown();
                }
            }
        }

        // リスナーを別スレッドから呼び、戻ったかどうかを返す
        private boolean returnsWithin(final FileOperator operator) throws InterruptedException {
            final CountDownLatch returned = new CountDownLatch(1);
            final Thread caller = new Thread(() -> {
                operator.removeTemporaryFiles();
                returned.countDown();
            });
            caller.start();
            return returned.await(AWAIT_SECONDS, TimeUnit.SECONDS);
        }

        @Test
        @DisplayName("掃除が終わっていなくても、リスナーは戻る")
        void listener_掃除の完了を待たずに戻る(@TempDir final Path tempDir) throws InterruptedException {
            final Blockable operator = new Blockable();
            ReflectionTestUtils.setField(operator, "pathEdinet", tempDir.resolve("edinet").toString());
            operator.pathDecode = tempDir.resolve("decode").toString();

            final boolean returned = returnsWithin(operator);
            final boolean cleanupFinishedBeforeReturn = operator.finished.getCount() == 0;
            operator.release.countDown();

            assertTrue(returned, "リスナーが戻らない");
            assertFalse(cleanupFinishedBeforeReturn);
            assertTrue(operator.finished.await(AWAIT_SECONDS, TimeUnit.SECONDS));
        }

        @Test
        @DisplayName("掃除は別のスレッドで実行され、スレッドには名前が付く")
        void listener_別スレッドで実行(@TempDir final Path tempDir) throws InterruptedException {
            final AtomicReference<Thread> runner = new AtomicReference<>();
            final CountDownLatch done = new CountDownLatch(1);
            final FileOperator operator = new FileOperator() {
                @Override
                void removeTemporaryFiles(final Path edinetRoot, final Path decodeRoot) {
                    runner.set(Thread.currentThread());
                    done.countDown();
                }
            };
            ReflectionTestUtils.setField(operator, "pathEdinet", tempDir.resolve("edinet").toString());
            operator.pathDecode = tempDir.resolve("decode").toString();

            returnsWithin(operator);

            assertTrue(done.await(AWAIT_SECONDS, TimeUnit.SECONDS));
            assertNotEquals(Thread.currentThread(), runner.get());
            assertEquals(FileOperator.CLEANUP_THREAD_NAME, runner.get().getName());
        }

        @Test
        @DisplayName("非同期にしても、掃除は最終的に実行され、古い一時物が削除される")
        void listener_最終的に削除される(@TempDir final Path tempDir) throws IOException, InterruptedException {
            final Path edinetDay = tempDir.resolve("edinet/2026/NOVEMBER/2026-11-27");
            Files.createDirectories(edinetDay);
            final Path part = edinetDay.resolve("S100AAAA.zip.1.part");
            Files.writeString(part, "x");
            Files.setLastModifiedTime(part, FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS)));
            final Blockable operator = new Blockable();
            ReflectionTestUtils.setField(operator, "pathEdinet", tempDir.resolve("edinet").toString());
            operator.pathDecode = tempDir.resolve("decode").toString();
            operator.release.countDown();

            assertTrue(returnsWithin(operator));

            assertTrue(operator.finished.await(AWAIT_SECONDS, TimeUnit.SECONDS));
            assertFalse(Files.exists(part));
        }

        @Test
        @DisplayName("掃除の中で例外が出ても、呼び出し側へ伝わらない")
        void listener_例外は呼び出し側へ伝わらない(@TempDir final Path tempDir) throws InterruptedException {
            final CountDownLatch thrown = new CountDownLatch(1);
            final FileOperator operator = new FileOperator() {
                @Override
                void removeTemporaryFiles(final Path edinetRoot, final Path decodeRoot) throws IOException {
                    thrown.countDown();
                    throw new IOException("boom");
                }
            };
            ReflectionTestUtils.setField(operator, "pathEdinet", tempDir.resolve("edinet").toString());
            operator.pathDecode = tempDir.resolve("decode").toString();

            assertDoesNotThrow(() -> operator.removeTemporaryFiles());
            assertTrue(thrown.await(AWAIT_SECONDS, TimeUnit.SECONDS));
        }
    }

    @Nested
    @DisplayName("findDecodedFile メソッド")
    class FindDecodedFile {

        @Test
        @DisplayName("対象ディレクトリにファイルが存在する→ファイル名のリストを返す")
        void findDecodedFile_ファイルあり_リストを返す(@TempDir final Path tempDir) throws IOException {
            final LocalDate targetDate = LocalDate.of(2024, 5, 1);
            final Path targetDir = buildTargetDir(tempDir, targetDate);
            Files.createDirectories(targetDir);
            Files.writeString(targetDir.resolve("doc1.xbrl"), "dummy1");
            Files.writeString(targetDir.resolve("doc2.xbrl"), "dummy2");

            fileOperator.pathDecode = tempDir.toString();

            final Optional<List<String>> result = fileOperator.findDecodedFile(targetDate);

            assertTrue(result.isPresent(), "Optional は present であること");
            final List<String> names = result.get();
            assertEquals(2, names.size());
            assertTrue(names.contains("doc1.xbrl"));
            assertTrue(names.contains("doc2.xbrl"));
        }

        @Test
        @DisplayName("対象ディレクトリが存在しない→Optional.empty を返す")
        void findDecodedFile_ディレクトリ不在_empty(@TempDir final Path tempDir) {
            fileOperator.pathDecode = tempDir.toString();

            final Optional<List<String>> result = fileOperator.findDecodedFile(LocalDate.of(2099, 12, 31));

            assertNotNull(result);
            assertTrue(result.isEmpty(), "ディレクトリ不在時は Optional.empty を返すこと");
        }

        @Test
        @DisplayName("対象ディレクトリが空→空のリストを返す")
        void findDecodedFile_空ディレクトリ_空リスト(@TempDir final Path tempDir) throws IOException {
            final LocalDate targetDate = LocalDate.of(2024, 1, 15);
            final Path targetDir = buildTargetDir(tempDir, targetDate);
            Files.createDirectories(targetDir);

            fileOperator.pathDecode = tempDir.toString();

            final Optional<List<String>> result = fileOperator.findDecodedFile(targetDate);

            assertTrue(result.isPresent(), "存在する空ディレクトリでは present であること");
            assertEquals(0, result.get().size(), "空ディレクトリは空のリストを返すこと");
        }

        @Test
        @DisplayName("月名フォルダ・年フォルダのパス構造を正しく解決する")
        void findDecodedFile_パス構造_正しく解決(@TempDir final Path tempDir) throws IOException {
            final LocalDate targetDate = LocalDate.of(2023, 7, 20);
            // FileOperator は "{prePath}/{year}/{Month}/{date}" のパスを参照する
            final Path targetDir = Path.of(
                    tempDir.toString(),
                    String.valueOf(targetDate.getYear()),
                    targetDate.getMonth().toString(),
                    targetDate.toString()
            );
            Files.createDirectories(targetDir);
            Files.writeString(targetDir.resolve("only.txt"), "only");

            fileOperator.pathDecode = tempDir.toString();

            final Optional<List<String>> result = fileOperator.findDecodedFile(targetDate);

            assertTrue(result.isPresent());
            assertEquals(List.of("only.txt"), result.get());
        }
    }

    /**
     * データ記述子を使い、エントリの宣言サイズが -1 になる ZIP を作る。
     *
     * @param zipPath ZIP ファイルの絶対パス
     * @param size    エントリの実際のバイト数
     * @throws IOException 入出力例外
     */
    private static void createStreamedZip(final Path zipPath, final int size) throws IOException {
        final java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(raw, Charset.forName("MS932"))) {
            final ZipEntry entry = new ZipEntry("s.bin");
            zos.putNextEntry(entry);
            zos.write(new byte[size]);
            zos.closeEntry();
        }
        Files.write(zipPath, raw.toByteArray());
    }

    private static void assertNoTemp(final Path dir) throws IOException {
        try (java.util.stream.Stream<Path> stream = Files.list(dir)) {
            assertEquals(List.of(), stream.map(p -> p.getFileName().toString())
                    .filter(n -> n.matches(".+\\.\\d+\\.tmp")).toList(), "一時ディレクトリが残らないこと");
        }
    }

    /**
     * ZIP データの構築用レコード。
     *
     * @param name    エントリ名
     * @param content バイトコンテンツ
     */
    private record ZipEntryData(String name, byte[] content) {
    }

    /**
     * テスト用に ZIP ファイルを作成する（FileOperator が読み取る MS932 をエントリ名エンコーディングに使用）。
     *
     * @param zipPath ZIP ファイルの絶対パス
     * @param entries 書き込むエントリ
     * @throws IOException 入出力例外
     */
    private static void createZip(final Path zipPath, final List<ZipEntryData> entries) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(
                new BufferedOutputStream(new FileOutputStream(zipPath.toFile())),
                Charset.forName("MS932")
        )) {
            for (final ZipEntryData entry : entries) {
                final ZipEntry zipEntry = new ZipEntry(entry.name());
                zos.putNextEntry(zipEntry);
                zos.write(entry.content());
                zos.closeEntry();
            }
        }
    }

    /**
     * findDecodedFile が参照するターゲットディレクトリを組み立てる。
     *
     * @param base       ベースとなる pathDecode
     * @param targetDate 提出日
     * @return ターゲットディレクトリパス
     */
    private static Path buildTargetDir(final Path base, final LocalDate targetDate) {
        return Path.of(
                base.toString(),
                String.valueOf(targetDate.getYear()),
                targetDate.getMonth().toString(),
                targetDate.toString()
        );
    }
}
