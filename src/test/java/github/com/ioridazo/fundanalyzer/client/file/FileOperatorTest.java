package github.com.ioridazo.fundanalyzer.client.file;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
            assertFalse(Files.exists(tempDir.resolve("broken-output.tmp")), "一時ディレクトリが残らないこと");
        }

        @Test
        @DisplayName("完全な zip→最終名に展開され、一時ディレクトリは残らない")
        void decodeZipFile_完全なzip_一時ディレクトリが残らない(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("ok.zip"), List.of(new ZipEntryData("a.txt", "A".getBytes(StandardCharsets.UTF_8))));
            final Path outputDir = tempDir.resolve("ok-output");

            fileOperator.decodeZipFile(tempDir.resolve("ok").toFile(), outputDir.toFile());

            assertEquals("A", Files.readString(outputDir.resolve("a.txt"), StandardCharsets.UTF_8));
            assertFalse(Files.exists(tempDir.resolve("ok-output.tmp")));
        }

        @Test
        @DisplayName("部分展開の最終名ディレクトリや古い一時ディレクトリが残っていても、完全な内容に置き換わる")
        void decodeZipFile_残骸がある_置き換わる(@TempDir final Path tempDir) throws IOException {
            createZip(tempDir.resolve("re.zip"), List.of(new ZipEntryData("new.txt", "N".getBytes(StandardCharsets.UTF_8))));
            final Path outputDir = tempDir.resolve("re-output");
            Files.createDirectories(outputDir);
            Files.writeString(outputDir.resolve("stale.txt"), "stale");
            Files.createDirectories(tempDir.resolve("re-output.tmp"));
            Files.writeString(tempDir.resolve("re-output.tmp").resolve("junk.txt"), "junk");

            fileOperator.decodeZipFile(tempDir.resolve("re").toFile(), outputDir.toFile());

            assertTrue(Files.exists(outputDir.resolve("new.txt")));
            assertFalse(Files.exists(outputDir.resolve("stale.txt")));
            assertFalse(Files.exists(outputDir.resolve("junk.txt")));
            assertFalse(Files.exists(tempDir.resolve("re-output.tmp")));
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
            Files.createDirectories(decode.resolve("S100AAAA.tmp"));
            Files.writeString(decode.resolve("S100AAAA.tmp").resolve("x.xbrl"), "x");
            Files.createDirectories(decode.resolve("S100BBBB"));
            Files.writeString(decode.resolve("S100BBBB").resolve("y.xbrl"), "y");
            Files.writeString(edinet.resolve("S100AAAA.zip.part"), "partial");
            Files.writeString(edinet.resolve("S100BBBB.zip"), "complete");

            FileOperator.removeTemporaryFiles(tempDir.resolve("edinet"), tempDir.resolve("decode"));

            assertFalse(Files.exists(edinet.resolve("S100AAAA.zip.part")));
            assertFalse(Files.exists(decode.resolve("S100AAAA.tmp")));
            assertTrue(Files.exists(edinet.resolve("S100BBBB.zip")));
            assertTrue(Files.exists(decode.resolve("S100BBBB").resolve("y.xbrl")));
        }

        @Test
        @DisplayName("対象のディレクトリが存在しない→例外なく終了する")
        void removeTemporaryFiles_ディレクトリ不在(@TempDir final Path tempDir) {
            assertDoesNotThrow(() -> FileOperator.removeTemporaryFiles(tempDir.resolve("none1"), tempDir.resolve("none2")));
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
