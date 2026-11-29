package github.com.ioridazo.fundanalyzer.client.edinet;

import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.AcquisitionRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListRequestParameter;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.request.ListType;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.EdinetResponse;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.Metadata;
import github.com.ioridazo.fundanalyzer.client.log.Category;
import github.com.ioridazo.fundanalyzer.client.log.FundanalyzerLogClient;
import github.com.ioridazo.fundanalyzer.client.log.Process;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerCircuitBreakerRecordException;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRestClientException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import io.micrometer.observation.annotation.Observed;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.UnknownContentTypeException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.StandardCopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

@Component
public class EdinetClient {

    private static final Logger log = LogManager.getLogger(EdinetClient.class);

    private static final String EDINET = "edinet";
    /** ダウンロード中のファイルに付ける接尾辞. */
    private static final String PART_SUFFIX = ".part";

    private final RestClient restClient;
    private final RetryTemplate retryTemplate;
    private final CircuitBreakerRegistry circuitBreaker;
    private final RateLimiterRegistry rateLimiterRegistry;

    @Value("${app.config.edinet.api-key}")
    String subscriptionKey;

    public EdinetClient(
            @Qualifier("restEdinet") final RestClient restClient,
            @Qualifier("retryEdinet") final RetryTemplate retryTemplate,
            final CircuitBreakerRegistry circuitBreaker,
            final RateLimiterRegistry rateLimiterRegistry) {
        this.restClient = restClient;
        this.retryTemplate = retryTemplate;
        this.circuitBreaker = circuitBreaker;
        this.rateLimiterRegistry = rateLimiterRegistry;
    }

    /**
     * EDINETの書類一覧API<br/>
     * 「メタデータのみ」または「提出書類一覧及びメタデータ」を取得できる
     *
     * @param parameter パラメータ
     * @return EdinetResponse
     * @throws FundanalyzerRestClientException 通知エラー時
     */
    @Observed
    public EdinetResponse list(final ListRequestParameter parameter) throws FundanalyzerRestClientException {
        if (ListType.DEFAULT.equals(parameter.type())) {
            log.info(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format("書類一覧（メタデータ）取得処理を実行します。\t取得対象日:{0}", parameter.date()),
                    Category.DOCUMENT,
                    Process.EDINET
            ));
        } else {
            log.info(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format("書類一覧（提出書類一覧及びメタデータ）取得処理を実行します。\t取得対象日:{0}", parameter.date()),
                    Category.DOCUMENT,
                    Process.EDINET
            ));
        }

        try {
            // retry
            final EdinetResponse edinetResponse = retryTemplate.execute(context -> {
                if (context.getRetryCount() > 0) {
                    if (ListType.DEFAULT.equals(parameter.type())) {
                        log.info(FundanalyzerLogClient.toClientLogObject(
                                MessageFormat.format(
                                        "通信に失敗したため、リトライ{0}回目の書類一覧（メタデータ）取得処理を実行します。\t取得対象日:{1}",
                                        context.getRetryCount() + 1,
                                        parameter.date()
                                ),
                                Category.DOCUMENT,
                                Process.EDINET
                        ));
                    } else {
                        log.info(FundanalyzerLogClient.toClientLogObject(
                                MessageFormat.format(
                                        "通信に失敗したため、リトライ{0}回目の書類一覧（提出書類一覧及びメタデータ）取得処理を実行します。\t取得対象日:{1}",
                                        context.getRetryCount() + 1,
                                        parameter.date()
                                ),
                                Category.DOCUMENT,
                                Process.EDINET
                        ));
                    }
                }

                // circuitBreaker
                return circuitBreaker.circuitBreaker(EDINET)
                        .executeSupplier(() -> {

                            // rateLimiter
                            return rateLimiterRegistry.rateLimiter(EDINET)
                                    .executeSupplier(() -> {

                                        try {
                                            // send
                                            return restClient.get()
                                                    .uri(
                                                            "/api/v2/documents.json?date={date}&type={type}&Subscription-Key={subscriptionKey}",
                                                            Map.of(
                                                                    "date", parameter.date().toString(),
                                                                    "type", parameter.type().toValue(),
                                                                    "subscriptionKey", subscriptionKey
                                                            ))
                                                    .retrieve()
                                                    .body(EdinetResponse.class);
                                        } catch (final RestClientResponseException e) {
                                            if (e.getStatusCode().is3xxRedirection()) {
                                                throw redirected(e, Category.DOCUMENT, Process.EDINET);
                                            }

                                            log.warn(FundanalyzerLogClient.toClientLogObject(
                                                    MessageFormat.format(
                                                            "EDINETから200以外のHTTPステータスコードが返却されました。" +
                                                            "\tHTTPステータスコード:{0}\tHTTPレスポンスボディ:{1}",
                                                            e.getStatusCode(),
                                                            e.getResponseBodyAsString()
                                                    ),
                                                    Category.DOCUMENT,
                                                    Process.EDINET
                                            ));

                                            if (e.getStatusCode().value() == 400) {
                                                throw new FundanalyzerRestClientException(
                                                        "リクエスト内容が誤っています。リクエストの内容（エンドポイント、パラメータの形式等）を見直してください。", e);
                                            } else if (e.getStatusCode().value() == 404) {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "データが取得できません。パラメータの設定値を見直してください。", e);
                                            } else if (e.getStatusCode().value() == 500) {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "EDINET のトップページ又は金融庁ウェブサイトの各種情報検索サービスにてメンテナンス等の情報を確認してください。", e);
                                            } else {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "EDINET API仕様書に規定されていないHTTPステータスコードが返却されました。スタックトレースを参考に詳細を確認してください。", e);
                                            }
                                        } catch (final ResourceAccessException e) {
                                            throw new FundanalyzerCircuitBreakerRecordException(
                                                    "IO系のエラーにより、HTTP通信に失敗しました。スタックトレースを参考に原因を特定してください。", e);
                                        } catch (final UnknownContentTypeException e) {
                                            log.warn(FundanalyzerLogClient.toClientLogObject(
                                                    MessageFormat.format(
                                                            "EDINETから想定外の形式の応答が返却されました。" +
                                                            "\tHTTPステータスコード:{0}\tContent-Type:{1}\tHTTPレスポンスボディ（先頭）:{2}",
                                                            e.getStatusCode().value(),
                                                            e.getContentType(),
                                                            EdinetZipResponse.toHeadText(e.getResponseBodyAsString())
                                                    ),
                                                    Category.DOCUMENT,
                                                    Process.EDINET
                                            ));
                                            throw new FundanalyzerCircuitBreakerRecordException(
                                                    "HttpMessageConverter応答を抽出するのに適したものが見つかりませんでした。" +
                                                    "外部機関のサービス稼働状況を確認してください。※システムメンテナンスの疑いあり", e
                                            );
                                        }
                                    });
                        });
            });

            if (ListType.DEFAULT.equals(parameter.type())) {
                log.info(FundanalyzerLogClient.toClientLogObject(
                        MessageFormat.format(
                                "書類一覧（メタデータ）を正常に取得しました。\t取得対象日:{0}\t対象ファイル件数:{1}",
                                parameter.date(),
                                Optional.ofNullable(edinetResponse)
                                        .map(EdinetResponse::metadata)
                                        .map(Metadata::resultset)
                                        .map(Metadata.ResultSet::count)
                                        .orElse("0")
                        ),
                        Category.DOCUMENT,
                        Process.EDINET
                ));
            } else {
                log.info(FundanalyzerLogClient.toClientLogObject(
                        "書類一覧（提出書類一覧及びメタデータ）を正常に取得しました。データベースへの登録作業を開始します。",
                        Category.DOCUMENT,
                        Process.EDINET
                ));
            }

            return edinetResponse;

        } catch (final RequestNotPermitted e) {
            throw new FundanalyzerRestClientException(EDINET + "との通信でレートリミッターが作動しました。", true);
        } catch (final CallNotPermittedException e) {
            throw new FundanalyzerRestClientException(EDINET + "との通信でサーキットブレーカーがオープンしました。", true);
        } catch (final Exception e) {
            throw new FundanalyzerRestClientException(e.getMessage(), e.getCause());
        }
    }

    /**
     * 書類取得API
     *
     * @param storagePath 保存先
     * @param parameter   パラメータ
     */
    @Observed
    public void acquisition(final File storagePath, final AcquisitionRequestParameter parameter) {
        makeDirectory(storagePath);

        try {
            // retry
            retryTemplate.execute(retryContext -> {
                if (retryContext.getRetryCount() == 0) {
                    log.info(FundanalyzerLogClient.toClientLogObject(
                            MessageFormat.format("書類のダウンロード処理を実行します。\t書類管理番号:{0}", parameter.docId()),
                            parameter.docId(),
                            Category.DOCUMENT,
                            Process.DOWNLOAD
                    ));
                } else {
                    log.info(FundanalyzerLogClient.toClientLogObject(
                            MessageFormat.format(
                                    "通信に失敗したため、リトライ{0}回目の書類のダウンロード処理を実行します。\t書類管理番号:{1}",
                                    retryContext.getRetryCount(),
                                    parameter.docId()
                            ),
                            parameter.docId(),
                            Category.DOCUMENT,
                            Process.DOWNLOAD
                    ));
                }

                // circuitBreaker
                return circuitBreaker.circuitBreaker(EDINET)
                        .executeSupplier(() -> {

                            // rateLimiter
                            return rateLimiterRegistry.rateLimiter(EDINET)
                                    .executeSupplier(() -> {

                                        try {
                                            // send
                                            return restClient.get()
                                                    .uri(
                                                            "/api/v2/documents/{docId}?type={type}&Subscription-Key={subscriptionKey}",
                                                            Map.of(
                                                                    "docId", parameter.docId(),
                                                                    "type", parameter.type().toValue(),
                                                                    "subscriptionKey", subscriptionKey
                                                            ))
                                                    .accept(MediaType.APPLICATION_OCTET_STREAM, MediaType.ALL)
                                                    .exchange((request, response) -> {
                                                        EdinetResponseErrorHandler.requireSuccess(request, response);
                                                        return copyFile(response, Paths.get(storagePath + "/" + parameter.docId() + ".zip"));
                                                    });
                                        } catch (final RestClientResponseException e) {
                                            if (e.getStatusCode().is3xxRedirection()) {
                                                throw redirected(e, Category.DOCUMENT, Process.DOWNLOAD);
                                            }

                                            if (e.getStatusCode().value() == 403) {
                                                log.info(FundanalyzerLogClient.toClientLogObject(
                                                        MessageFormat.format(
                                                                "EDINETから200以外のHTTPステータスコードが返却されました。" +
                                                                "\tHTTPステータスコード:{0}\tHTTPレスポンスボディ:{1}",
                                                                e.getStatusCode(),
                                                                e.getResponseBodyAsString()
                                                        ),
                                                        parameter.docId(),
                                                        Category.DOCUMENT,
                                                        Process.DOWNLOAD
                                                ));
                                            } else {
                                                log.warn(FundanalyzerLogClient.toClientLogObject(
                                                        MessageFormat.format(
                                                                "EDINETから200以外のHTTPステータスコードが返却されました。" +
                                                                "\tHTTPステータスコード:{0}\tHTTPレスポンスボディ:{1}",
                                                                e.getStatusCode(),
                                                                e.getResponseBodyAsString()
                                                        ),
                                                        parameter.docId(),
                                                        Category.DOCUMENT,
                                                        Process.DOWNLOAD
                                                ));
                                            }

                                            if (e.getStatusCode().value() == 400) {
                                                throw new FundanalyzerRestClientException(
                                                        "リクエスト内容が誤っています。リクエストの内容（エンドポイント、パラメータの形式等）を見直してください。", e);
                                            } else if (e.getStatusCode().value() == 404) {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "データが取得できません。パラメータの設定値を見直してください。対象の書類が非開示となっている可能性があります。", e);
                                            } else if (e.getStatusCode().value() == 403
                                                       && "The request is blocked.".contains(e.getResponseBodyAsString())) {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "リクエストがブロックされました。対象の書類を確認してください。", e);
                                            } else if (e.getStatusCode().value() == 500) {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "EDINET のトップページ又は金融庁ウェブサイトの各種情報検索サービスにてメンテナンス等の情報を確認してください。", e);
                                            } else {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "EDINET API仕様書に規定されていないHTTPステータスコードが返却されました。スタックトレースを参考に詳細を確認してください。", e);
                                            }
                                        } catch (final ResourceAccessException e) {
                                            if (e.getCause() instanceof FileAlreadyExistsException) {
                                                // ファイルが既に存在していた場合、throwしない
                                                return null;
                                            } else {
                                                throw new FundanalyzerCircuitBreakerRecordException(
                                                        "IO系のエラーにより、HTTP通信に失敗しました。スタックトレースを参考に原因を特定してください。", e);
                                            }
                                        }
                                    });
                        });
            });

            log.info(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format("書類のダウンロードが正常に実行されました。\t書類管理番号:{0}", parameter.docId()),
                    parameter.docId(),
                    Category.DOCUMENT,
                    Process.DOWNLOAD
            ));
        } catch (final RequestNotPermitted e) {
            throw new FundanalyzerRestClientException(EDINET + "との通信でレートリミッターが作動しました。", true);
        } catch (final CallNotPermittedException e) {
            throw new FundanalyzerRestClientException(EDINET + "との通信でサーキットブレーカーがオープンしました。", true);
        } catch (final Exception e) {
            // 通信の途中切断や書き込みの失敗（IO 起因）は一時的な失敗として再試行できる状態にする
            throw new FundanalyzerRestClientException(
                    e.getMessage(), e.getCause(), isTransientIoFailure(e));
        }
    }

    private static boolean isTransientIoFailure(final Exception e) {
        return e instanceof FundanalyzerCircuitBreakerRecordException
               && e.getCause() instanceof ResourceAccessException;
    }

    /**
     * ファイルの保存先が存在しなかったら作成する
     *
     * @param storagePath 保存先
     */
    void makeDirectory(final File storagePath) {
        if (!storagePath.exists()) {
            //noinspection ResultOfMethodCallIgnored
            storagePath.mkdirs();
        }
    }

    /**
     * リダイレクト応答をログに出力し、サーキットブレーカーの失敗として扱う例外にする
     *
     * @param e        リダイレクト応答
     * @param category ログのカテゴリ
     * @param process  ログの処理
     * @return サーキットブレーカーの失敗として扱う例外
     */
    static FundanalyzerCircuitBreakerRecordException redirected(
            final RestClientResponseException e, final Category category, final Process process) {
        final String message = MessageFormat.format(
                "EDINETからリダイレクトが返却されました。接続先が移転した可能性があるため、base-uri を確認してください。"
                + "\tHTTPステータスコード:{0}\t移転先:{1}",
                e.getStatusCode().value(),
                EdinetResponseErrorHandler.locationOf(e)
        );
        log.warn(FundanalyzerLogClient.toClientLogObject(message, category, process));
        return new FundanalyzerCircuitBreakerRecordException(message, e);
    }

    /**
     * ダウンロードしたファイルが zip であることを確かめて保存する
     *
     * <p>一時ファイル（{@code <保存先>.part}）へ全量を書き、本文の長さが応答の Content-Length と一致することを
     * 確かめてから、最終名へアトミックに移す。失敗時は一時ファイルを削除する。
     * 最終名のファイルが存在するときは、完全に保存済みとして {@link FileAlreadyExistsException} を投げる。
     *
     * @param response HTTP レスポンス
     * @param path     保存先
     * @return null
     * @throws IOException エラー発生時
     */
    @SuppressWarnings("SameReturnValue")
    Object copyFile(final ClientHttpResponse response, final Path path)
            throws IOException {
        final InputStream file =
                EdinetZipResponse.requireZip(response, Category.DOCUMENT);
        if (Files.exists(path)) {
            log.error(FundanalyzerLogClient.toClientLogObject(
                    MessageFormat.format("重複ファイル：\"{0}\"", path),
                    Category.DOCUMENT,
                    Process.DOWNLOAD
            ));
            throw new FileAlreadyExistsException(path.toString());
        }

        // 同じ書類を同時に処理しても一時ファイルが衝突しないよう、名前を一意にする
        final Path dir = path.toAbsolutePath().getParent();
        final Path fileName = path.getFileName();
        if (dir == null || fileName == null) {
            throw new IOException("保存先のパスが不正です。");
        }
        final Path part = Files.createTempFile(dir, fileName + ".", PART_SUFFIX);
        try {
            final long copied = Files.copy(
                    file, part, StandardCopyOption.REPLACE_EXISTING);
            final HttpHeaders headers = response.getHeaders();
            final long expected = headers.getContentLength();
            if (expected >= 0
                && !headers.containsHeader(HttpHeaders.CONTENT_ENCODING)
                && copied != expected) {
                throw new IOException(MessageFormat.format(
                        "ダウンロードしたファイルの大きさが応答の"
                        + " Content-Length と一致しません。\t期待:{0}\t実際:{1}",
                        expected, copied));
            }
            Files.move(part, path, StandardCopyOption.ATOMIC_MOVE);
        } catch (final IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(part);
            } catch (final IOException deleteFailure) {
                e.addSuppressed(deleteFailure);
            }
            throw e;
        }
        return null;
    }

    public static class RecordFailurePredicate implements Predicate<Throwable> {

        @Override
        public boolean test(final Throwable throwable) {
            return throwable instanceof FundanalyzerCircuitBreakerRecordException;
        }
    }
}
