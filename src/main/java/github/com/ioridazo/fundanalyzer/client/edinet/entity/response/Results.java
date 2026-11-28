package github.com.ioridazo.fundanalyzer.client.edinet.entity.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Optional;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Results(
        // 連番
        @JsonProperty("seqNumber") String seqNumber,
        // 書類管理番号
        @JsonProperty("docID") String docId,
        // 提出者EDINETコード
        @JsonProperty("edinetCode") String edinetCode,
        // 提出者証券コード
        @JsonProperty("secCode") String secCode,
        // 提出者法人番号
        @JsonProperty("JCN") String jcn,
        // 提出者名
        @JsonProperty("filerName") String filerName,
        // ファンドコード
        @JsonProperty("fundCode") String fundCode,
        // 府令コード
        @JsonProperty("ordinanceCode") String ordinanceCode,
        // 様式コード
        @JsonProperty("formCode") String formCode,
        // 書類種別コード
        @JsonProperty("docTypeCode") String docTypeCode,
        // 期間（自）
        @JsonProperty("periodStart") String periodStart,
        // 期間（至）
        @JsonProperty("periodEnd") String periodEnd,
        // 提出日時
        @JsonProperty("submitDateTime") String submitDateTime,
        // 提出書類概要
        @JsonProperty("docDescription") String docDescription,
        //発行会社EDINETコード
        @JsonProperty("issuerEdinetCode") String issuerEdinetCode,
        // 対象EDINETコード
        @JsonProperty("subjectEdinetCode") String subjectEdinetCode,
        // 小会社EDINETコード
        @JsonProperty("subsidiaryEdinetCode") String subsidiaryEdinetCode,
        // 臨報提出事由
        @JsonProperty("currentReportReason") String currentReportReason,
        // 親書類管理番号
        @JsonProperty("parentDocID") String parentDocID,
        // 操作日時
        @JsonProperty("opeDateTime") String opeDateTime,
        // 取下区分
        @JsonProperty("withdrawalStatus") String withdrawalStatus,
        // 書類情報修正区分
        @JsonProperty("docInfoEditStatus") String docInfoEditStatus,
        // 開示不開示区分
        @JsonProperty("disclosureStatus") String disclosureStatus,
        // XBRL有無フラグ
        @JsonProperty("xbrlFlag") String xbrlFlag,
        // PDF有無フラグ
        @JsonProperty("pdfFlag") String pdfFlag,
        // 代替書面・添付文書有無フラグ
        @JsonProperty("attachDocFlag") String attachDocFlag,
        // 英文ファイル有無フラグ
        @JsonProperty("englishDocFlag") String englishDocFlag
) {

    public Optional<String> getEdinetCode() {
        return Optional.ofNullable(edinetCode);
    }

    public Optional<String> getDocTypeCode() {
        return Optional.ofNullable(docTypeCode);
    }

    public Optional<String> getPeriodEnd() {
        return Optional.ofNullable(periodEnd);
    }

    public Optional<String> getParentDocID() {
        return Optional.ofNullable(parentDocID);
    }
}
