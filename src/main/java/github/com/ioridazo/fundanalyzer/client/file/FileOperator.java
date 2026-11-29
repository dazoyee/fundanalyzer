package github.com.ioridazo.fundanalyzer.client.file;

import github.com.ioridazo.fundanalyzer.client.log.Category;
import github.com.ioridazo.fundanalyzer.client.log.FundanalyzerLogClient;
import github.com.ioridazo.fundanalyzer.client.log.Process;
import io.micrometer.observation.annotation.Observed;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Component
public class FileOperator {

    private static final Logger log = LogManager.getLogger(FileOperator.class);

    @Value("${app.settings.file.path.company.company}")
    String pathCompany;
    @Value("${app.settings.file.path.company.zip}")
    String pathCompanyZip;
    @Value("${app.settings.file.path.edinet}")
    String pathEdinet;
    @Value("${app.settings.file.path.decode}")
    String pathDecode;

    private static final Pattern DRIVE_PREFIX = Pattern.compile("^[A-Za-z]:");
    static final String TEMP_DIR_SUFFIX = ".tmp";
    private static final int TEMP_SCAN_DEPTH = 5;
    private static final int MAX_LOGGED_ENTRY_NAME = 100;

    FileOperator() {
    }

    /**
     * ZIPファイルをデコードする
     *
     * <p>展開先の外へ出るエントリ（親ディレクトリへの遡り、絶対パス、ドライブ文字つきの名前）を含む場合は、
     * 解凍を中止して例外とする。展開は一時ディレクトリ（{@code <展開先>.tmp}）へ行い、全エントリの展開に成功してから
     * 展開先へアトミックに移す。失敗時は一時ディレクトリを削除し、展開先は作られない。
     *
     * @param fileInputPath  入力ファイルパス
     * @param fileOutputPath 出力ファイルパス
     * @throws IOException IOException
     */
    @Observed
    public void decodeZipFile(final File fileInputPath, final File fileOutputPath) throws IOException {
        log.info(FundanalyzerLogClient.toClientLogObject(
                MessageFormat.format("zipファイルの解凍処理を実行します。\tパス:{0}", fileInputPath.getPath()),
                Category.DOCUMENT,
                Process.DECODE
        ));

        final Path output = fileOutputPath.toPath().toAbsolutePath().normalize();
        final Path temp = output.resolveSibling(output.getFileName() + TEMP_DIR_SUFFIX);
        try {
            deleteRecursively(temp);
            extract(new File(fileInputPath + ".zip"), temp);
            // 最終名のディレクトリは、完全に展開できたことの印になる。部分展開の残りは置き換える。
            deleteRecursively(output);
            Files.move(temp, output, StandardCopyOption.ATOMIC_MOVE);
        } catch (final IOException | RuntimeException e) {
            try {
                deleteRecursively(temp);
            } catch (final IOException deleteFailure) {
                e.addSuppressed(deleteFailure);
            }
            throw e;
        }

        log.info(FundanalyzerLogClient.toClientLogObject(
                MessageFormat.format("zipファイルの解凍処理が正常に実行されました。\tパス:{0}", fileOutputPath.getPath()),
                Category.DOCUMENT,
                Process.DECODE
        ));
    }

    private static void extract(final File zipFile, final Path outputDir) throws IOException {
        final Path root = outputDir.toAbsolutePath().normalize();
        final byte[] buffer = new byte[8192];

        try (ZipInputStream zis = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(zipFile)), Charset.forName("MS932"))) {

            Files.createDirectories(root);

            ZipEntry zipEntry = zis.getNextEntry();
            while (zipEntry != null) {
                final Path target = resolveEntry(root, zipEntry.getName());

                if (zipEntry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(target))) {
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            out.write(buffer, 0, len);
                        }
                    }
                }
                zipEntry = zis.getNextEntry();
            }
        }
    }

    /**
     * エントリ名を展開先の配下のパスへ解決する。配下に収まらない名前は拒否する。
     *
     * @param root      展開先（絶対・正規化済み）
     * @param entryName エントリ名
     * @return 書き出し先
     * @throws IOException 展開先の外へ出る名前のとき
     */
    static Path resolveEntry(final Path root, final String entryName) throws IOException {
        final String name = entryName.replace('\\', '/');
        if (name.startsWith("/") || DRIVE_PREFIX.matcher(name).find() || name.indexOf('\0') >= 0) {
            throw rejected(entryName);
        }
        final Path target;
        try {
            target = root.resolve(name).normalize();
        } catch (final InvalidPathException e) {
            throw rejected(entryName);
        }
        if (!target.startsWith(root) || target.equals(root)) {
            throw rejected(entryName);
        }
        return target;
    }

    private static IOException rejected(final String entryName) {
        final String printable = entryName.replaceAll("\\p{Cntrl}", "?");
        final String shortened = printable.length() > MAX_LOGGED_ENTRY_NAME
                ? printable.substring(0, MAX_LOGGED_ENTRY_NAME) + "..." : printable;
        return new IOException("展開先の外へ出るエントリを検出したため、解凍を中止しました。\tエントリ名:" + shortened);
    }

    private static void deleteRecursively(final Path dir) throws IOException {
        if (!Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            for (final Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    /**
     * 取得済みの zip ファイルが存在するかを返す
     *
     * @param fileInputPath 入力ファイルパス（拡張子を除く）
     * @return 存在するとき true
     */
    public boolean zipExists(final File fileInputPath) {
        return new File(fileInputPath + ".zip").isFile();
    }

    /**
     * 起動時に、ダウンロード・解凍の途中で残った一時物（{@code *.zip.part}、{@code *.tmp} ディレクトリ）を削除する。
     * 最終名のファイル・ディレクトリは対象にしない。失敗しても起動は止めない。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void removeTemporaryFiles() {
        try {
            removeTemporaryFiles(Path.of(pathEdinet), Path.of(pathDecode));
        } catch (final IOException | RuntimeException e) {
            log.warn(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format("一時ファイルの削除に失敗しました。\t{0}", e.getMessage()),
                    Category.DOCUMENT,
                    Process.DECODE
            ));
        }
    }

    static void removeTemporaryFiles(final Path edinetRoot, final Path decodeRoot) throws IOException {
        if (Files.isDirectory(edinetRoot, LinkOption.NOFOLLOW_LINKS)) {
            try (Stream<Path> walk = Files.walk(edinetRoot, TEMP_SCAN_DEPTH)) {
                for (final Path p : walk.filter(f -> Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)
                                                     && f.getFileName().toString().endsWith(".zip.part")).toList()) {
                    Files.deleteIfExists(p);
                }
            }
        }
        if (Files.isDirectory(decodeRoot, LinkOption.NOFOLLOW_LINKS)) {
            try (Stream<Path> walk = Files.walk(decodeRoot, TEMP_SCAN_DEPTH)) {
                for (final Path p : walk.filter(f -> Files.isDirectory(f, LinkOption.NOFOLLOW_LINKS)
                                                     && f.getFileName().toString().endsWith(TEMP_DIR_SUFFIX)).toList()) {
                    deleteRecursively(p);
                }
            }
        }
    }

    /**
     * デコード済みのファイルを取得する
     *
     * @param targetDate 提出日
     * @return ファイルリスト
     */
    public Optional<List<String>> findDecodedFile(final LocalDate targetDate) {
        return Optional.ofNullable(makeTargetPath(pathDecode, targetDate).listFiles())
                .map(Arrays::stream)
                .map(fileList -> fileList.map(File::getName))
                .map(Stream::toList)
                .or(Optional::empty);
    }

    private File makeTargetPath(final String prePath, final LocalDate targetDate) {
        return new File(String.format("%s/%d/%s/%s", prePath, targetDate.getYear(), targetDate.getMonth(), targetDate));
    }
}
