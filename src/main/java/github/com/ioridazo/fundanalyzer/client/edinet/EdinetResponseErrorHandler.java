package github.com.ioridazo.fundanalyzer.client.edinet;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * EDINET のリダイレクト応答を HTTP エラーとして扱う。
 */
public final class EdinetResponseErrorHandler {

    private static final String NONE = "(none)";
    private static final String UNPARSEABLE = "(unparseable)";

    private EdinetResponseErrorHandler() {
    }

    /**
     * リダイレクト応答（3xx）を、移転先からクエリを除いた HTTP エラーとして投げる。
     * RestClient の defaultStatusHandler に渡す。
     *
     * @param request  リクエスト
     * @param response リダイレクト応答
     * @throws IOException 応答の読み取りに失敗したとき
     */
    public static void handleRedirect(
            final HttpRequest request, final ClientHttpResponse response)
            throws IOException {
        // 移転先の URL やクエリに API キーが含まれうるため、
        // 本文は捨て、Location はクエリを除いて渡す
        final HttpStatusCode statusCode = response.getStatusCode();
        final String rawLocation =
                response.getHeaders().getFirst(HttpHeaders.LOCATION);
        final String location = sanitizeLocation(rawLocation);
        final HttpHeaders headers = new HttpHeaders();
        if (rawLocation != null && !rawLocation.isEmpty()) {
            headers.set(HttpHeaders.LOCATION, location);
        }
        final String message = "Redirect returned. status="
                + statusCode.value() + " location=" + location;
        throw new RestClientResponseException(
                message,
                statusCode,
                response.getStatusText(),
                headers,
                new byte[0],
                StandardCharsets.UTF_8);
    }

    /**
     * 応答のステータスが成功でなければ HTTP エラーとして投げる。
     * 応答本文を自前で読む exchange で、retrieve と同じ失敗にするために使う。
     *
     * @param request  リクエスト
     * @param response 応答
     * @throws IOException 応答の読み取りに失敗したとき
     */
    public static void requireSuccess(
            final HttpRequest request, final ClientHttpResponse response)
            throws IOException {
        final HttpStatusCode statusCode = response.getStatusCode();
        if (statusCode.is3xxRedirection()) {
            handleRedirect(request, response);
        }
        if (statusCode.isError()) {
            final byte[] body =
                    StreamUtils.copyToByteArray(response.getBody());
            final MediaType contentType =
                    response.getHeaders().getContentType();
            final Charset charset =
                    contentType == null ? null : contentType.getCharset();
            if (statusCode.is4xxClientError()) {
                throw HttpClientErrorException.create(
                        statusCode, response.getStatusText(),
                        response.getHeaders(), body, charset);
            }
            throw HttpServerErrorException.create(
                    statusCode, response.getStatusText(),
                    response.getHeaders(), body, charset);
        }
    }

    /**
     * 例外が持つ Location ヘッダを取り出す。
     *
     * @param e HTTP エラー
     * @return Location ヘッダ。無い場合は (none)
     */
    public static String locationOf(final RestClientResponseException e) {
        final HttpHeaders headers = e.getResponseHeaders();
        return sanitizeLocation(headers == null ? null : headers.getFirst(HttpHeaders.LOCATION));
    }

    /**
     * Location からクエリ、フラグメント、ユーザー情報を除去する。
     *
     * @param location Location ヘッダー
     * @return 秘密情報を含まない Location
     */
    public static String sanitizeLocation(final String location) {
        if (location == null || location.isEmpty()) {
            return NONE;
        }
        try {
            final URI uri = new URI(location);
            if (!uri.isAbsolute()) {
                final String path = uri.getPath();
                return path == null || path.isEmpty() ? NONE : path;
            }
            if (uri.getScheme() == null || uri.getHost() == null) {
                return UNPARSEABLE;
            }
            final StringBuilder sanitized = new StringBuilder()
                    .append(uri.getScheme())
                    .append("://");
            sanitized.append(uri.getHost());
            if (uri.getPort() != -1) {
                sanitized.append(':').append(uri.getPort());
            }
            if (uri.getPath() != null) {
                sanitized.append(uri.getPath());
            }
            return sanitized.toString();
        } catch (final URISyntaxException e) {
            return UNPARSEABLE;
        }
    }
}
