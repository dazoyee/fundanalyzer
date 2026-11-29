package github.com.ioridazo.fundanalyzer.exception;

import java.io.IOException;

/**
 * zip の展開が、展開後の総サイズまたはエントリ数の上限を超えた失敗.
 * 同じ zip を再度展開しても結果は変わらないため、一時的な失敗
 * （{@link FundanalyzerTransientFileException}）とは区別する。
 */
public class FundanalyzerZipLimitException extends IOException {

    /**
     * コンストラクタ.
     *
     * @param message メッセージ
     */
    public FundanalyzerZipLimitException(final String message) {
        super(message);
    }
}
