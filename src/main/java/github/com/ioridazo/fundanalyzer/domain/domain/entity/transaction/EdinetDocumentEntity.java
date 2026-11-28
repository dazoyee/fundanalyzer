package github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction;

import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.Results;
import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.GeneratedValue;
import org.seasar.doma.GenerationType;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.time.LocalDateTime;
import java.util.Optional;

@Entity(immutable = true)
@Table(name = "edinet_document")
public record EdinetDocumentEntity(

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Integer id,

        String docId,

        // 提出者EDINETコード
        String edinetCode,

        // 提出者証券コード
        String secCode,

        // 提出者法人番号
        String jcn,

        // 提出者名
        String filerName,

        // ファンドコード
        String fundCode,

        // 府令コード
        String ordinanceCode,

        // 様式コード
        String formCode,

        // 書類種別コード
        String docTypeCode,

        // 期間（自）
        String periodStart,

        // 期間（至）
        String periodEnd,

        // 提出日時
        String submitDateTime,

        // 提出書類概要
        String docDescription,

        //発行会社EDINETコード
        String issuerEdinetCode,

        // 対象EDINETコード
        String subjectEdinetCode,

        // 小会社EDINETコード
        String subsidiaryEdinetCode,

        // 臨報提出事由
        String currentReportReason,

        // 親書類管理番号
        String parentDocId,

        // 操作日時
        String opeDateTime,

        // 取下区分
        String withdrawalStatus,

        // 書類情報修正区分
        String docInfoEditStatus,

        // 開示不開示区分
        String disclosureStatus,

        // XBRL有無フラグ
        String xbrlFlag,

        // PDF有無フラグ
        String pdfFlag,

        // 代替書面・添付文書有無フラグ
        String attachDocFlag,

        // 英文ファイル有無フラグ
        String englishDocFlag,

        // 登録日
        @Column(updatable = false)
        LocalDateTime createdAt
) {

    public static EdinetDocumentEntity of(final Results results, final LocalDateTime createdAt) {
        return new EdinetDocumentEntity(
                null,
                results.docId(),
                results.getEdinetCode().orElse(null),
                results.secCode(),
                results.jcn(),
                results.filerName(),
                results.fundCode(),
                results.ordinanceCode(),
                results.formCode(),
                results.getDocTypeCode().orElse(null),
                results.periodStart(),
                results.getPeriodEnd().orElse(null),
                results.submitDateTime(),
                results.docDescription(),
                results.issuerEdinetCode(),
                results.subjectEdinetCode(),
                results.subsidiaryEdinetCode(),
                results.currentReportReason(),
                results.getParentDocID().orElse(null),
                results.opeDateTime(),
                results.withdrawalStatus(),
                results.docInfoEditStatus(),
                results.disclosureStatus(),
                results.xbrlFlag(),
                results.pdfFlag(),
                results.attachDocFlag(),
                results.englishDocFlag(),
                createdAt
        );
    }

    public Optional<String> getEdinetCode() {
        return Optional.ofNullable(edinetCode);
    }

    public Optional<String> getPeriodStart() {
        return Optional.ofNullable(periodStart);
    }

    public Optional<String> getPeriodEnd() {
        return Optional.ofNullable(periodEnd);
    }

    public Optional<String> getDocDescription() {
        return Optional.ofNullable(docDescription);
    }

    public Optional<String> getParentDocId() {
        return Optional.ofNullable(parentDocId);
    }
}
