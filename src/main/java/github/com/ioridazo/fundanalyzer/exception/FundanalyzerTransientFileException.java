package github.com.ioridazo.fundanalyzer.exception;

import java.io.IOException;

/**
 * ファイルの移動など、時間をおけば成功しうる一時的な失敗.
 * zip の中身が壊れている場合の失敗とは区別する。
 */
public class FundanalyzerTransientFileException extends IOException {

    public FundanalyzerTransientFileException(
            final String message, final Throwable cause) {
        super(message, cause);
    }
}
