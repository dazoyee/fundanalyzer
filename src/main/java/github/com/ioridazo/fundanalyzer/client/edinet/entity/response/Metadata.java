package github.com.ioridazo.fundanalyzer.client.edinet.entity.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Metadata(
        // タイトル
        @JsonProperty("title") String title,
        // パラメータ
        @JsonProperty("parameter") Parameter parameter,
        // 結果セット
        @JsonProperty("resultset") ResultSet resultset,
        // 書類一覧更新日時
        @JsonProperty("processDateTime") String processDateTime,
        // ステータス
        @JsonProperty("status") String status,
        // メッセージ
        @JsonProperty("message") String message
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Parameter(
            // ファイル日付
            @JsonProperty("date") String date,
            // 取得情報
            @JsonProperty("type") String type
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResultSet(
            // 件数
            @JsonProperty("count") String count
    ) {
    }
}
