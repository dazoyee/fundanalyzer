package github.com.ioridazo.fundanalyzer.domain.interactor;

import github.com.ioridazo.fundanalyzer.client.edinet.EdinetClient;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionType;
import github.com.ioridazo.fundanalyzer.client.file.FileOperator;
import github.com.ioridazo.fundanalyzer.client.log.Category;
import github.com.ioridazo.fundanalyzer.client.log.FundanalyzerLogClient;
import github.com.ioridazo.fundanalyzer.client.log.Process;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.ScrapingKeywordDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.ScrapingKeywordEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.CreatedType;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentTypeCode;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.FinancialStatementEnum;
import github.com.ioridazo.fundanalyzer.domain.domain.jsoup.XbrlScraping;
import github.com.ioridazo.fundanalyzer.domain.domain.jsoup.bean.FinancialTableResultBean;
import github.com.ioridazo.fundanalyzer.domain.domain.jsoup.bean.Unit;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.CompanySpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.DocumentSpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.FinancialStatementSpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.SubjectSpecification;
import github.com.ioridazo.fundanalyzer.domain.usecase.ScrapingUseCase;
import github.com.ioridazo.fundanalyzer.domain.value.BsSubject;
import github.com.ioridazo.fundanalyzer.domain.value.Company;
import github.com.ioridazo.fundanalyzer.domain.value.Document;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerBadDataException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerFileException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerNotExistException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerTransientFileException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRuntimeException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerScrapingException;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.util.Pair;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

@Component
public class ScrapingInteractor implements ScrapingUseCase {

    private static final Logger log = LogManager.getLogger(ScrapingInteractor.class);
    private static final Pattern SUBJECT_MATCH_WHITESPACE = Pattern.compile("[\\s\u3000]+");

    private final ScrapingKeywordDao scrapingKeywordDao;
    private final CompanySpecification companySpecification;
    private final SubjectSpecification subjectSpecification;
    private final DocumentSpecification documentSpecification;
    private final FinancialStatementSpecification financialStatementSpecification;
    private final XbrlScraping xbrlScraping;
    private final FileOperator fileOperator;
    private final EdinetClient edinetClient;

    @Value("${app.settings.file.path.edinet}")
    String pathEdinet;
    @Value("${app.settings.file.path.decode}")
    String pathDecode;
    @Value("${app.config.scraping.number-of-shares-lower-limit}")
    long numberOfSharesLowerLimit;

    public ScrapingInteractor(
            final ScrapingKeywordDao scrapingKeywordDao,
            final CompanySpecification companySpecification,
            final SubjectSpecification subjectSpecification,
            final DocumentSpecification documentSpecification,
            final FinancialStatementSpecification financialStatementSpecification,
            final XbrlScraping xbrlScraping,
            final FileOperator fileOperator,
            final EdinetClient edinetClient) {
        this.scrapingKeywordDao = scrapingKeywordDao;
        this.companySpecification = companySpecification;
        this.subjectSpecification = subjectSpecification;
        this.documentSpecification = documentSpecification;
        this.financialStatementSpecification = financialStatementSpecification;
        this.xbrlScraping = xbrlScraping;
        this.fileOperator = fileOperator;
        this.edinetClient = edinetClient;
    }

    /**
     * ドキュメントをダウンロードする
     *
     * @param document ドキュメント
     */
    @Override
    public void download(final Document document) {
        final long startTime = System.currentTimeMillis();

        try {
            // ファイル取得
            edinetClient.acquisition(
                    makeTargetPath(pathEdinet, document.submitDate()),
                    new AcquisitionRequestParameter(document.documentId(), AcquisitionType.DEFAULT)
            );
            documentSpecification.updateDownloadToDone(document);

            // ファイル解凍
            fileOperator.decodeZipFile(
                    makeTargetPath(pathEdinet, document.submitDate(), document.documentId()),
                    makeTargetPath(pathDecode, document.submitDate(), document.documentId())
            );
            documentSpecification.updateDecodeToDone(document);

        } catch (FundanalyzerRestClientException e) {
            log.error(FundanalyzerLogClient.toInteractorLogObject(
                    MessageFormat.format(
                            "書類のダウンロード処理に失敗しました。スタックトレースから原因を確認してください。" +
                            "\t処理対象日:{0}\t書類管理番号:{1}\n{2}",
                            document.submitDate(),
                            document.documentId(),
                            e.getMessage()
                    ),
                    document,
                    Category.SCRAPING,
                    Process.DOWNLOAD,
                    System.currentTimeMillis() - startTime
            ), e);
            if (e.isRetry()) {
                documentSpecification.updateDownloadToHalfWay(document);
            } else {
                documentSpecification.updateDownloadToError(document);
            }
        } catch (FundanalyzerTransientFileException e) {
            logTransientDecodeFailure(document, e);
        } catch (IOException | RuntimeException e) {
            handleDecodeFailure(document, e, startTime);
        }
    }

    /**
     * ダウンロード済みの zip を再解凍する.
     * zip が無ければ、ダウンロードを未処理に戻して取得からやり直す。
     *
     * @param document ドキュメント
     */
    @Override
    public void decode(final Document document) {
        final long startTime = System.currentTimeMillis();

        final File zipBase = makeTargetPath(
                pathEdinet, document.submitDate(), document.documentId());
        if (!fileOperator.zipExists(zipBase)) {
            documentSpecification.updateDownloadToNotYet(document);
            download(document);
            return;
        }

        try {
            fileOperator.decodeZipFile(zipBase, makeTargetPath(
                    pathDecode, document.submitDate(), document.documentId()));
            documentSpecification.updateDecodeToDone(document);
        } catch (FundanalyzerTransientFileException e) {
            logTransientDecodeFailure(document, e);
        } catch (IOException | RuntimeException e) {
            handleDecodeFailure(document, e, startTime);
        }
    }

    // 一時的な失敗は ERROR にせず、解凍が未完了のまま残して次回の処理で再解凍する
    private void logTransientDecodeFailure(
            final Document document, final IOException e) {
        log.warn(FundanalyzerLogClient.toInteractorLogObject(
                MessageFormat.format(
                        "zipファイルの解凍後の移動に失敗しました。"
                        + "再試行できる状態で残します。"
                        + "\t処理対象日:{0}\t書類管理番号:{1}\n{2}",
                        document.submitDate(),
                        document.documentId(),
                        e.getMessage()
                ),
                document,
                Category.SCRAPING,
                Process.DECODE
        ));
    }

    private void handleDecodeFailure(
            final Document document,
            final Exception e,
            final long startTime) {
        log.error(FundanalyzerLogClient.toInteractorLogObject(
                MessageFormat.format(
                        "zipファイルの解凍処理に失敗しました。"
                        + "スタックトレースから原因を確認してください。"
                        + "\t処理対象日:{0}\t書類管理番号:{1}\n{2}",
                        document.submitDate(),
                        document.documentId(),
                        e.getMessage()
                ),
                document,
                Category.SCRAPING,
                Process.DECODE,
                System.currentTimeMillis() - startTime
        ), e);
        documentSpecification.updateDecodeToError(document);
    }

    /**
     * 貸借対照表をスクレイピングする
     *
     * @param document ドキュメント
     */
    @Override
    public void bs(final Document document) {
        executeScraping(
                FinancialStatementEnum.BALANCE_SHEET,
                document,
                (company, targetFile) -> {
                    final List<FinancialTableResultBean> resultBeanList =
                            xbrlScraping.scrapeFinancialStatement(targetFile.getFirst(), targetFile.getSecond().keyword());

                    resultBeanList.forEach(resultBean -> resultBean.getSubject()
                            .map(this::normalizeSubjectForMatching)
                            .flatMap(subjectSpecification::findBsSubject)
                            .ifPresent(subject -> financialStatementSpecification.insert(
                                    company,
                                    FinancialStatementEnum.BALANCE_SHEET,
                                    subject.getId(),
                                    document,
                                    parseValue(resultBean.currentValue(), resultBean.unit(), document).orElse(null),
                                    CreatedType.AUTO
                            ))
                    );

                    doBsOptionOfTotalFixedLiabilitiesIfTarget(company, document);
                    doBsOptionOfTotalInvestmentsAndOtherAssetsIfTarget(company, document);
                }
        );
    }

    /**
     * 損益計算書をスクレイピングする
     *
     * @param document ドキュメント
     */
    @Override
    public void pl(final Document document) {
        executeScraping(
                FinancialStatementEnum.PROFIT_AND_LESS_STATEMENT,
                document,
                (company, targetFile) -> {
                    final List<FinancialTableResultBean> resultBeanList =
                            xbrlScraping.scrapeFinancialStatement(targetFile.getFirst(), targetFile.getSecond().keyword());

                    resultBeanList.forEach(resultBean -> resultBean.getSubject()
                            .map(this::normalizeSubjectForMatching)
                            .flatMap(subjectSpecification::findPlSubject)
                            .ifPresent(subject -> financialStatementSpecification.insert(
                                    company,
                                    FinancialStatementEnum.PROFIT_AND_LESS_STATEMENT,
                                    subject.getId(),
                                    document,
                                    parseValue(resultBean.currentValue(), resultBean.unit(), document).orElse(null),
                                    CreatedType.AUTO
                            ))
                    );
                }
        );
    }

    /**
     * 株式総数をスクレイピングする
     *
     * @param document ドキュメント
     */
    @Override
    public void ns(final Document document) {
        executeScraping(
                FinancialStatementEnum.TOTAL_NUMBER_OF_SHARES,
                document,
                (company, targetFile) -> {
                    final String value = xbrlScraping.scrapeNumberOfShares(targetFile.getFirst(), targetFile.getSecond().keyword());
                    final Long parsedValue = parseValue(value, document)
                            .orElseThrow(() -> new FundanalyzerScrapingException("株式総数を数値として解釈できなかったため、株式総数取得に失敗しました。"));
                    validateNumberOfShares(parsedValue);

                    financialStatementSpecification.insert(
                            company,
                            FinancialStatementEnum.TOTAL_NUMBER_OF_SHARES,
                            "0",
                            document,
                            parsedValue,
                            CreatedType.AUTO
                    );

                }
        );
    }

    /**
     * フォルダから処理対象のファイルを取得する
     *
     * @param targetFile 対象フォルダ
     * @param fs         財務諸表種別
     * @param document   ドキュメント
     * @return 対象ファイルとそのキーワード
     */
    Pair<File, ScrapingKeywordEntity> findTargetFile(
            final File targetFile, final FinancialStatementEnum fs, final Document document) {
        for (final ScrapingKeywordEntity scrapingKeyword : sortedScrapingKeywordList(scrapingKeywordDao.selectByFinancialStatementId(fs.getId()))) {
            final Optional<File> findFile = xbrlScraping.findFile(targetFile, scrapingKeyword, document);

            if (findFile.isPresent()) {
                return Pair.of(findFile.get(), scrapingKeyword);
            }
        }
        throw new FundanalyzerFileException("キーワードに合致するファイルが存在しませんでした。");
    }

    String normalizeSubjectForMatching(final String subject) {
        return SUBJECT_MATCH_WHITESPACE.matcher(subject).replaceAll("");
    }

    /**
     * スクレイピングするためのキーワードを並び替える
     *
     * @param list スクレイピングキーワードリスト
     * @return スクレイピングキーワードリスト
     */
    List<ScrapingKeywordEntity> sortedScrapingKeywordList(final List<ScrapingKeywordEntity> list) {
        return list.stream()
                .sorted(Comparator.comparing(e -> e.getPriority().orElse(99)))
                .toList();
    }

    /**
     * 固定負債合計に関する貸借対照表のオプション処理を実行する
     *
     * @param company  企業情報
     * @param document ドキュメント
     */
    void doBsOptionOfTotalFixedLiabilitiesIfTarget(final Company company, final Document document) {
        final Optional<Long> totalCurrentLiabilities = financialStatementSpecification.findValue(
                FinancialStatementEnum.BALANCE_SHEET,
                document,
                subjectSpecification.findBsSubject(BsSubject.BsEnum.TOTAL_CURRENT_LIABILITIES)
        );
        final Optional<Long> totalLiabilities = financialStatementSpecification.findValue(
                FinancialStatementEnum.BALANCE_SHEET,
                document,
                subjectSpecification.findBsSubject(BsSubject.BsEnum.TOTAL_LIABILITIES)
        );

        if ((totalCurrentLiabilities.isPresent() && totalLiabilities.isPresent())
            && (totalCurrentLiabilities.get().equals(totalLiabilities.get()))) {
            financialStatementSpecification.insertWithoutValidation(
                    company,
                    FinancialStatementEnum.BALANCE_SHEET,
                    subjectSpecification.findBsSubject(BsSubject.BsEnum.TOTAL_FIXED_LIABILITIES).get(0).getId(),
                    document,
                    0L,
                    CreatedType.AUTO
            );

            log.info(FundanalyzerLogClient.toInteractorLogObject(
                    MessageFormat.format(
                            "[貸借対照表] の \"固定負債合計\" が存在しなかったため、\"0\" にてデータベースに登録しました。" +
                            "\t企業コード:{0}\t書類ID:{1}\t流動負債合計:{2}\t負債合計:{3}",
                            company.code(),
                            document.documentId(),
                            totalCurrentLiabilities.get(),
                            totalLiabilities.get()
                    ),
                    document,
                    Category.SCRAPING,
                    Process.BS
            ));
        }
    }

    /**
     * 投資その他の資産合計に関する貸借対照表のオプション処理を実行する
     *
     * @param company  企業情報
     * @param document ドキュメント
     */
    void doBsOptionOfTotalInvestmentsAndOtherAssetsIfTarget(final Company company, final Document document) {
        if (List.of(
                DocumentTypeCode.DTC_140,
                DocumentTypeCode.DTC_150,
                DocumentTypeCode.DTC_160,
                DocumentTypeCode.DTC_170
        ).contains(document.documentTypeCode())
            && !financialStatementSpecification.isPresentTotalInvestmentsAndOtherAssets(document)) {
            financialStatementSpecification.insertWithoutValidation(
                    company,
                    FinancialStatementEnum.BALANCE_SHEET,
                    subjectSpecification.findBsSubject(BsSubject.BsEnum.TOTAL_INVESTMENTS_AND_OTHER_ASSETS).get(0).getId(),
                    document,
                    0L,
                    CreatedType.AUTO
            );

            log.info(FundanalyzerLogClient.toInteractorLogObject(
                    MessageFormat.format(
                            "[貸借対照表] の \"投資その他の資産合計\" が存在しなかったため、\"0\" にてデータベースに登録しました。" +
                            "\t企業コード:{0}\t書類ID:{1}\t書類種別コード:{2}",
                            company.code(),
                            document.documentId(),
                            document.documentTypeCode().toValue() + "（" + document.documentTypeCode().getName() + "）"
                    ),
                    document,
                    Category.SCRAPING,
                    Process.BS
            ));
        }
    }

    /**
     * スクレイピングを実行する
     *
     * @param fs         財務諸表種別
     * @param document   ドキュメント
     * @param doScraping 財務諸表別処理実行
     */
    private void executeScraping(
            final FinancialStatementEnum fs,
            final Document document,
            final BiConsumer<Company, Pair<File, ScrapingKeywordEntity>> doScraping) {
        final long startTime = System.currentTimeMillis();
        final Company company = companySpecification.findCompanyByEdinetCode(document.edinetCode())
                .orElseThrow(FundanalyzerRuntimeException::new);
        final File targetDirectory = makeDocumentPath(pathDecode, document.submitDate(), document.documentId());

        logScrapingStart(fs, document, targetDirectory, startTime);

        try {
            final Pair<File, ScrapingKeywordEntity> targetFile = findTargetFile(targetDirectory, fs, document);
            doScraping.accept(company, targetFile);
            logScrapingSuccess(fs, document, company, targetFile.getFirst(), startTime);
            documentSpecification.updateFsToDone(document, fs, targetFile.getFirst().getPath());
        } catch (final FundanalyzerFileException e) {
            documentSpecification.updateFsToError(document, fs);
            logScrapingError(fs, document, company, targetDirectory, startTime, e,
                    "キーワードに合致するファイルが存在しませんでした。", Level.INFO);
        } catch (final FundanalyzerScrapingException | FundanalyzerBadDataException | FundanalyzerNotExistException e) {
            documentSpecification.updateFsToError(document, fs);
            logScrapingError(fs, document, company, targetDirectory, startTime, e,
                    "スタックトレースを参考に原因を確認してください。", Level.WARN);
        }
    }

    /**
     * スクレイピング開始のログを出力する
     *
     * @param fs              財務諸表種別
     * @param document        ドキュメント
     * @param targetDirectory 対象ディレクトリ
     * @param startTime       開始時刻（ミリ秒）
     */
    private void logScrapingStart(
            final FinancialStatementEnum fs,
            final Document document,
            final File targetDirectory,
            final long startTime) {
        log.info(FundanalyzerLogClient.toInteractorLogObject(
                MessageFormat.format("[{0}] のスクレイピング処理を開始します。\tパス:{1}",
                        fs.getName(),
                        targetDirectory.getPath()),
                document,
                Category.SCRAPING,
                Process.of(fs),
                System.currentTimeMillis() - startTime
        ));
    }

    /**
     * スクレイピング成功のログを出力する
     *
     * @param fs         財務諸表種別
     * @param document   ドキュメント
     * @param company    企業
     * @param targetFile 対象ファイル
     * @param startTime  開始時刻（ミリ秒）
     */
    private void logScrapingSuccess(
            final FinancialStatementEnum fs,
            final Document document,
            final Company company,
            final File targetFile,
            final long startTime) {
        log.info(FundanalyzerLogClient.toInteractorLogObject(
                MessageFormat.format(
                        "次のスクレイピング情報を正常に登録しました。" +
                        "\n企業コード:{0}\tEDINETコード:{1}\t財務諸表名:{2}\tファイル名:{3}",
                        company.code(),
                        company.edinetCode(),
                        fs.getName(),
                        targetFile.getPath()
                ),
                document,
                Category.SCRAPING,
                Process.of(fs),
                System.currentTimeMillis() - startTime
        ));
    }

    /**
     * スクレイピング失敗のログを指定レベルで出力する
     *
     * @param fs              財務諸表種別
     * @param document        ドキュメント
     * @param company         企業
     * @param targetDirectory 対象ディレクトリ
     * @param startTime       開始時刻（ミリ秒）
     * @param cause           発生した例外
     * @param detail          エラー詳細メッセージ
     * @param level           ログレベル
     */
    private void logScrapingError(
            final FinancialStatementEnum fs,
            final Document document,
            final Company company,
            final File targetDirectory,
            final long startTime,
            final Throwable cause,
            final String detail,
            final Level level) {
        log.log(level, FundanalyzerLogClient.toInteractorLogObject(
                MessageFormat.format(
                        "スクレイピング処理の過程でエラー発生しました。" + detail +
                        "\n企業コード:{0}\tEDINETコード:{1}\t財務諸表名:{2}\tファイルパス:{3}",
                        company.code(),
                        company.edinetCode(),
                        fs.getName(),
                        targetDirectory.getPath()),
                document,
                Category.SCRAPING,
                Process.of(fs),
                System.currentTimeMillis() - startTime
        ), cause);
    }

    /**
     * 値×単位
     *
     * @param value 値
     * @param unit  単位
     * @return 値
     */
    private Optional<Long> parseValue(final String value, final Unit unit, final Document document) {
        return parseValue(value, document).map(l -> l * unit.getValue());
    }

    /**
     * 数値を解析する
     *
     * @param value 数値
     * @return 値
     */
    private Optional<Long> parseValue(final String value, final Document document) {
        try {
            return Optional.of(value)
                    .filter(v -> !v.isBlank())
                    .filter(v -> !" ".equals(v))
                    .map(s -> Long.parseLong(s
                            .replace("※ ", "")
                            .replace("※1", "").replace("※１", "")
                            .replace("※2", "").replace("※２", "")
                            .replace("※3", "").replace("※３", "")
                            .replace("※4", "").replace("※４", "")
                            .replace("※5", "").replace("※５", "")
                            .replace("※6", "").replace("※６", "")
                            .replace("※7", "").replace("※７", "")
                            .replace("※8", "").replace("※８", "")
                            .replace("※9", "").replace("※９", "")
                            .replace("※10", "").replace("※11", "")
                            .replace("※12", "").replace("※13", "")
                            .replace("※14", "").replace("※15", "")
                            .replace("※16", "").replace("※17", "")
                            .replace("注1", "").replace("注１", "")
                            .replace("注2", "").replace("注２", "")
                            .replace("注3", "").replace("注３", "")
                            .replace("注4", "").replace("注４", "")
                            .replace("注5", "").replace("注５", "")
                            .replace("*1", "").replace("*2", "")
                            .replace("株", "")
                            .replace("－", "0").replace("―", "0")
                            .replace("-", "0")
                            .replace(" ", "").replace(" ", "")
                            .replace(",", "")
                            .replace("　", "")
                            .replace("△", "-")
                    ));
        } catch (NumberFormatException e) {
            log.warn(FundanalyzerLogClient.toInteractorLogObject(
                    MessageFormat.format(
                            "数値を正常に認識できなかったため、NULLで登録します。\tvalue:{0}",
                            value
                    ),
                    document,
                    Category.SCRAPING,
                    Process.SCRAPING
            ));
            return Optional.empty();
        }
    }

    private void validateNumberOfShares(final long numberOfShares) {
        if (numberOfShares < numberOfSharesLowerLimit) {
            throw new FundanalyzerScrapingException(
                    MessageFormat.format(
                            "株式総数が想定下限を下回ったため、株式総数取得に失敗しました。 value:{0} lowerLimit:{1}",
                            numberOfShares,
                            numberOfSharesLowerLimit
                    )
            );
        }
    }

    /**
     * ファイルパスを生成する
     *
     * @param prePath    前パス
     * @param targetDate 対象日
     * @return ファイルパス
     */
    private File makeTargetPath(final String prePath, final LocalDate targetDate) {
        return new File(String.format("%s/%d/%s/%s", prePath, targetDate.getYear(), targetDate.getMonth(), targetDate));
    }

    /**
     * ファイルパスを生成する
     *
     * @param prePath    前パス
     * @param targetDate 対象日
     * @param docId      書類ID
     * @return ファイルパス
     */
    private File makeTargetPath(final String prePath, final LocalDate targetDate, final String docId) {
        return new File(String.format("%s/%d/%s/%s/%s", prePath, targetDate.getYear(), targetDate.getMonth(), targetDate, docId));
    }

    /**
     * フォルダパスを生成する
     *
     * @param prePath    前パス
     * @param targetDate 対象日
     * @param docId      書類ID
     * @return フォルダパス
     */
    private File makeDocumentPath(final String prePath, final LocalDate targetDate, final String docId) {
        return new File(String.format("%s/%d/%s/%s/%s/XBRL/PublicDoc", prePath, targetDate.getYear(), targetDate.getMonth(), targetDate, docId));
    }
}
