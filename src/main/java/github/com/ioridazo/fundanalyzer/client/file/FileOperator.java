package github.com.ioridazo.fundanalyzer.client.file;

import github.com.ioridazo.fundanalyzer.client.log.Category;
import github.com.ioridazo.fundanalyzer.client.log.FundanalyzerLogClient;
import github.com.ioridazo.fundanalyzer.client.log.Process;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerTransientFileException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerZipLimitException;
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
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.text.MessageFormat;
import java.time.Instant;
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
    private String pathEdinet;
    @Value("${app.settings.file.path.decode}")
    String pathDecode;

    /** 展開後の総サイズの上限(バイト). */
    @Value("${app.config.scraping.decode-limit.max-total-bytes}")
    private long maxTotalBytes = Long.MAX_VALUE;
    /** 展開するエントリ数の上限（ディレクトリも数える）. */
    @Value("${app.config.scraping.decode-limit.max-entries}")
    private int maxEntries = Integer.MAX_VALUE;

    /** 移動の再試行の既定の待ち時間(ミリ秒). */
    private static final int MOVE_RETRY_INTERVAL_MILLIS = 200;
    /** 移動を試みる回数. */
    private static final int MOVE_ATTEMPTS = 3;
    /** 一時名に使う乱数. */
    private static final SecureRandom RANDOM = new SecureRandom();
    /** 一時ディレクトリの作成を試みる回数. */
    private static final int TEMP_CREATE_ATTEMPTS = 10;
    /** ドライブ文字で始まるエントリ名を判定する正規表現. */
    private static final Pattern DRIVE_PREFIX = Pattern.compile("^[A-Za-z]:");
    /** 解凍の途中のディレクトリ名に付ける接尾辞. */
    static final String TEMP_DIR_SUFFIX = ".tmp";
    /** 起動時の一時物の探索で辿る深さ（年/月/提出日/名前）. */
    private static final int TEMP_SCAN_DEPTH = 4;
    /** 提出日のディレクトリ名を判定する正規表現. */
    private static final Pattern DATE_NAME =
            Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    /** ダウンロード中の zip の名前（一意の数字を含む）. */
    private static final Pattern PART_NAME =
            Pattern.compile("^.+\\.zip\\.\\d+\\.part$");
    /** 解凍中のディレクトリの名前（一意の数字を含む）. */
    private static final Pattern TEMP_NAME =
            Pattern.compile("^.+\\.\\d+\\.tmp$");
    /** 拒否したエントリ名をログに出すときの最大文字数. */
    private static final int MAX_LOGGED_ENTRY_NAME = 100;
    /** 展開時に読み書きするバッファの大きさ. */
    private static final int BUFFER_SIZE = 8192;

    /** 一時物の掃除を行うスレッドの名前. */
    static final String CLEANUP_THREAD_NAME = "temporary-file-cleanup";

    /** このインスタンスの生成時刻。これより新しい一時物は掃除の対象にしない. */
    private final Instant startedAt = Instant.now();

    /** 移動を再試行するときの待ち時間(ミリ秒). */
    int moveRetryIntervalMillis = MOVE_RETRY_INTERVAL_MILLIS;

    FileOperator() {
    }

    /**
     * 展開の上限を差し替える（Spring を通さずに生成するテスト用）.
     *
     * @param totalBytes 展開後の総サイズの上限(バイト)
     * @param entries    エントリ数の上限
     */
    final void limitTo(final long totalBytes, final int entries) {
        this.maxTotalBytes = totalBytes;
        this.maxEntries = entries;
    }

    /**
     * ZIPファイルをデコードする.
     *
     * <p>展開先の外へ出るエントリ（親ディレクトリへの遡り、絶対パス、
     * ドライブ文字つきの名前）を含む場合は、解凍を中止して例外とする。
     * 展開は一時ディレクトリ（{@code <展開先>.tmp}）へ行い、全エントリの
     * 展開に成功してから展開先へアトミックに移す。
     * 失敗時は一時ディレクトリを削除し、展開先は作られない。
     * 展開後の総サイズまたはエントリ数が上限を超えたときは、展開を中止して
     * {@link FundanalyzerZipLimitException} とする。
     *
     * @param fileInputPath  入力ファイルパス
     * @param fileOutputPath 出力ファイルパス
     * @throws IOException IOException
     */
    @Observed
    public void decodeZipFile(final File fileInputPath,
                              final File fileOutputPath) throws IOException {
        log.info(FundanalyzerLogClient.toClientLogObject(
                MessageFormat.format(
                        "zipファイルの解凍処理を実行します。\tパス:{0}",
                        fileInputPath.getPath()),
                Category.DOCUMENT,
                Process.DECODE
        ));

        final Path output =
                fileOutputPath.toPath().toAbsolutePath().normalize();
        final Path temp = createTempDirectory(output);
        try {
            extract(new File(fileInputPath + ".zip"), temp);
            try {
                // 既存の展開先は削除せず、展開した内容だけを移す
                promote(temp, output);
            } catch (final IOException moveFailure) {
                throw new FundanalyzerTransientFileException(
                        "展開した内容の移動に失敗しました。時間をおいて再試行できます。",
                        moveFailure);
            }
            deleteRecursively(temp);
        } catch (final IOException | RuntimeException e) {
            try {
                deleteRecursively(temp);
            } catch (final IOException deleteFailure) {
                e.addSuppressed(deleteFailure);
            }
            throw e;
        }

        log.info(FundanalyzerLogClient.toClientLogObject(
                MessageFormat.format(
                        "zipファイルの解凍処理が正常に実行されました。\tパス:{0}",
                        fileOutputPath.getPath()),
                Category.DOCUMENT,
                Process.DECODE
        ));
    }

    private void extract(final File zipFile, final Path outputDir)
            throws IOException {
        final Path root = outputDir.toAbsolutePath().normalize();
        final byte[] buffer = new byte[BUFFER_SIZE];

        try (ZipInputStream zis = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(zipFile)),
                Charset.forName("MS932"))) {

            Files.createDirectories(root);

            long totalBytes = 0;
            int entries = 0;
            ZipEntry zipEntry = zis.getNextEntry();
            while (zipEntry != null) {
                entries++;
                if (entries > maxEntries) {
                    throw limitExceeded("エントリ数", maxEntries, zipFile);
                }
                final Path target = resolveEntry(root, zipEntry.getName());

                if (zipEntry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    final Path parent = target.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    try (OutputStream out = new BufferedOutputStream(
                            Files.newOutputStream(target))) {
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            // 宣言サイズは信用せず、実際に読んだ量で判定する
                            totalBytes += len;
                            if (totalBytes > maxTotalBytes) {
                                throw limitExceeded(
                                    "総サイズ(バイト)", maxTotalBytes, zipFile);
                            }
                            out.write(buffer, 0, len);
                        }
                    }
                }
                zipEntry = zis.getNextEntry();
            }
        }
    }

    private static FundanalyzerZipLimitException limitExceeded(
            final String kind, final long limit, final File zipFile) {
        return new FundanalyzerZipLimitException(MessageFormat.format(
                "zipの展開が上限を超えたため、解凍を中止しました。\t種類:{0}\t上限:{1}\tファイル:{2}",
                kind, String.valueOf(limit), zipFile.getName()));
    }

    // エントリ名を展開先の配下のパスへ解決する。配下に収まらない名前は拒否する。
    static Path resolveEntry(final Path root, final String entryName)
            throws IOException {
        final String name = entryName.replace('\\', '/');
        if (name.startsWith("/")
            || DRIVE_PREFIX.matcher(name).find()
            || name.indexOf('\0') >= 0) {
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
                ? printable.substring(0, MAX_LOGGED_ENTRY_NAME) + "..."
                : printable;
        return new IOException(
                "展開先の外へ出るエントリを検出したため、解凍を中止しました。"
                + "\tエントリ名:" + shortened);
    }

    private static void deleteRecursively(final Path dir) throws IOException {
        if (!Files.exists(dir, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            final List<Path> all =
                    walk.sorted(Comparator.reverseOrder()).toList();
            for (final Path p : all) {
                Files.deleteIfExists(p);
            }
        }
    }

    /**
     * 取得済みの zip ファイルが存在するかを返す.
     *
     * @param fileInputPath 入力ファイルパス（拡張子を除く）
     * @return 存在するとき true
     */
    public boolean zipExists(final File fileInputPath) {
        return new File(fileInputPath + ".zip").isFile();
    }

    /**
     * 起動時に、途中で残った一時物の削除を別スレッドで始める.
     *
     * <p>書類ディレクトリの走査は大きくなりうるため、起動完了のイベントの中では行わない。
     * ここでは名前を付けた仮想スレッドを起こして戻り、起動完了（ReadinessState）を待たせない。
     * 削除の対象は {@code *.zip.part} と {@code *.tmp} ディレクトリで、
     * 最終名のファイル・ディレクトリは対象にしない。
     * 最終更新がこのインスタンスの生成時刻以降のものは、起動後に始まった処理の
     * 一時物とみなして削除しない。
     * 失敗しても起動は止めず、警告を記録するだけにする。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void removeTemporaryFiles() {
        Thread.ofVirtual().name(CLEANUP_THREAD_NAME).start(() -> {
            try {
                removeTemporaryFiles(Path.of(pathEdinet), Path.of(pathDecode));
            } catch (final IOException | RuntimeException e) {
                log.warn(FundanalyzerLogClient.toClientLogObject(
                        MessageFormat.format(
                                "一時ファイルの削除に失敗しました。\t{0}",
                                e.getMessage()),
                        Category.DOCUMENT,
                        Process.DECODE
                ));
            }
        });
    }

    void removeTemporaryFiles(final Path edinetRoot,
                              final Path decodeRoot) throws IOException {
        if (Files.isDirectory(edinetRoot, LinkOption.NOFOLLOW_LINKS)) {
            try (Stream<Path> walk = Files.walk(edinetRoot, TEMP_SCAN_DEPTH)) {
                final List<Path> parts = walk
                        .filter(p -> isOwnTemporary(edinetRoot, p))
                        .filter(FileOperator::isPartFile)
                        .filter(this::isOlderThanStartup).toList();
                for (final Path p : parts) {
                    deleteQuietly(p);
                }
            }
        }
        if (Files.isDirectory(decodeRoot, LinkOption.NOFOLLOW_LINKS)) {
            try (Stream<Path> walk = Files.walk(decodeRoot, TEMP_SCAN_DEPTH)) {
                final List<Path> dirs = walk
                        .filter(p -> isOwnTemporary(decodeRoot, p))
                        .filter(FileOperator::isTempDir)
                        .filter(this::isOlderThanStartup).toList();
                for (final Path p : dirs) {
                    deleteQuietly(p);
                }
            }
        }
    }

    // 最終更新がインスタンスの生成より前のものだけを、前回以前の残りとみなす
    private boolean isOlderThanStartup(final Path path) {
        try {
            return Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS)
                    .toInstant().isBefore(startedAt);
        } catch (final IOException e) {
            return false;
        }
    }

    // 1 件の失敗を記録して続ける
    private void deleteQuietly(final Path path) {
        try {
            deleteTemporary(path);
        } catch (final IOException | RuntimeException e) {
            log.warn(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format(
                            "一時ファイルの削除に失敗しました。\t{0}\t{1}",
                            nameOf(path), e.getMessage()),
                    Category.DOCUMENT,
                    Process.DECODE
            ));
        }
    }

    void deleteTemporary(final Path path) throws IOException {
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            deleteRecursively(path);
        } else {
            Files.deleteIfExists(path);
        }
    }

    // 保存先の「年/月/提出日」の直下にある一時物だけを、この処理が作ったものとみなす
    private static boolean isOwnTemporary(final Path root, final Path path) {
        if (root.relativize(path).getNameCount() != TEMP_SCAN_DEPTH) {
            return false;
        }
        final Path day = path.getParent();
        return day != null && DATE_NAME.matcher(nameOf(day)).matches();
    }

    // 展開先と同じ親に「名前.一意の数字.tmp」を作る。同時実行でも衝突しない。
    private static Path createTempDirectory(final Path output)
            throws IOException {
        final Path parent = output.getParent();
        if (parent == null) {
            throw new IOException("展開先の親ディレクトリがありません。");
        }
        Files.createDirectories(parent);
        for (int i = 0; i < TEMP_CREATE_ATTEMPTS; i++) {
            final Path candidate = parent.resolve(nameOf(output) + "."
                    + Long.toUnsignedString(RANDOM.nextLong()) + TEMP_DIR_SUFFIX);
            try {
                return Files.createDirectory(candidate);
            } catch (final FileAlreadyExistsException e) {
                // 重複したときは作り直す
            }
        }
        throw new IOException("一時ディレクトリを作成できませんでした。");
    }

    /**
     * 展開した一時ディレクトリの内容を展開先へ移す.
     *
     * <p>展開先が無ければディレクトリごと移し、あれば内容だけを上書きで移す。
     * ディレクトリのアトミックな移動に失敗したときは、通常の移動、
     * ファイル単位の移動の順に切り替える（Windows でファイルが掴まれている場合など）。
     */
    private void promote(final Path temp, final Path output) throws IOException {
        if (Files.exists(output, LinkOption.NOFOLLOW_LINKS)) {
            mergeInto(temp, output);
            return;
        }
        final Path parent = output.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try {
            retrying(() -> atomicMove(temp, output));
            return;
        } catch (final IOException atomicFailure) {
            log.warn(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format(
                            "アトミックな移動に失敗したため通常の移動に切り替えます。\t{0}",
                            atomicFailure.getClass().getSimpleName()),
                    Category.DOCUMENT,
                    Process.DECODE
            ));
        }
        try {
            retrying(() -> plainMove(temp, output));
            return;
        } catch (final IOException plainFailure) {
            deleteRecursively(output);
        }
        try {
            Files.createDirectories(output);
            mergeInto(temp, output);
        } catch (final IOException | RuntimeException e) {
            // この呼び出しで作った展開先だけを片付ける
            try {
                deleteRecursively(output);
            } catch (final IOException deleteFailure) {
                e.addSuppressed(deleteFailure);
            }
            throw e;
        }
    }

    private void mergeInto(final Path source, final Path target)
            throws IOException {
        final List<Path> entries;
        try (Stream<Path> walk = Files.walk(source)) {
            entries = walk.toList();
        }
        for (final Path entry : entries) {
            final Path destination = target.resolve(source.relativize(entry).toString());
            if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
                Files.createDirectories(destination);
            } else {
                moveFileWithFallback(entry, destination);
            }
        }
    }

    /** 再試行する処理. */
    @FunctionalInterface
    private interface IoAction {
        void run() throws IOException;
    }

    // Windows でほかのプロセスがハンドルを開いているとアクセス拒否になりうるため、
    // 短い間隔で数回やり直す。
    private void retrying(final IoAction action) throws IOException {
        for (int attempt = 1;; attempt++) {
            try {
                action.run();
                return;
            } catch (final AccessDeniedException e) {
                if (attempt >= MOVE_ATTEMPTS) {
                    throw e;
                }
                try {
                    Thread.sleep(moveRetryIntervalMillis);
                } catch (final InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    void atomicMove(final Path source, final Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
    }

    void plainMove(final Path source, final Path target) throws IOException {
        Files.move(source, target);
    }

    void moveFile(final Path source, final Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    void copyFile(final Path source, final Path target) throws IOException {
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private void moveFileWithFallback(final Path source, final Path target)
            throws IOException {
        try {
            retrying(() -> moveFile(source, target));
        } catch (final IOException moveFailure) {
            try {
                retrying(() -> copyFile(source, target));
                Files.deleteIfExists(source);
            } catch (final IOException copyFailure) {
                moveFailure.addSuppressed(copyFailure);
                throw moveFailure;
            }
        }
    }

    private static String nameOf(final Path path) {
        final Path name = path.getFileName();
        return name == null ? "" : name.toString();
    }

    private static boolean isPartFile(final Path path) {
        return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
               && PART_NAME.matcher(nameOf(path)).matches();
    }

    private static boolean isTempDir(final Path path) {
        return Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
               && TEMP_NAME.matcher(nameOf(path)).matches();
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
