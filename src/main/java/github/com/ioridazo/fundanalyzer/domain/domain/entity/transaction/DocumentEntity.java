package github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction;

import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.Results;
import github.com.ioridazo.fundanalyzer.domain.value.Document;
import github.com.ioridazo.fundanalyzer.exception.FundanalyzerRuntimeException;
import lombok.Builder;
import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Builder
@Entity(immutable = true)
@Table(name = "document")
public record DocumentEntity(

        Integer id,

        @Id
        String documentId,

        @Column(updatable = false)
        String documentTypeCode,

        @Column(updatable = false)
        String edinetCode,

        @Column
        LocalDate documentPeriod,

        @Column(updatable = false)
        LocalDate submitDate,

        String downloaded,

        String decoded,

        String scrapedNumberOfShares,

        String numberOfSharesDocumentPath,

        String scrapedBs,

        String bsDocumentPath,

        String scrapedPl,

        String plDocumentPath,

        String scrapedCf,

        String cfDocumentPath,

        String removed,

        @Column(updatable = false)
        LocalDateTime createdAt,

        LocalDateTime updatedAt
) {

    public static DocumentEntity of(
            final LocalDate submitDate,
            final LocalDate documentPeriod,
            final Results results,
            final LocalDateTime nowLocalDateTime) {
        return DocumentEntity.builder()
                .documentId(results.docId())
                .documentTypeCode(results.getDocTypeCode().orElse(null))
                .edinetCode(results.getEdinetCode().orElse(null))
                .documentPeriod(documentPeriod)
                .submitDate(submitDate)
                .createdAt(nowLocalDateTime)
                .updatedAt(nowLocalDateTime)
                .build();
    }

    public static DocumentEntity ofUpdateStoreToDone(final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .downloaded(DocumentStatus.DONE.toValue())
                .decoded(DocumentStatus.DONE.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateDownloadToDone(final Document document, final LocalDateTime nowLocalDateTime) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .downloaded(DocumentStatus.DONE.toValue())
                .updatedAt(nowLocalDateTime)
                .build();
    }

    /**
     * ダウンロードを未処理に戻す更新用のエンティティ.
     *
     * @param document  ドキュメント
     * @param updatedAt 更新日時
     * @return 更新用エンティティ
     */
    public static DocumentEntity ofUpdateDownloadToNotYet(
            final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .downloaded(DocumentStatus.NOT_YET.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateDownloadToHalfWay(final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .downloaded(DocumentStatus.HALF_WAY.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateDownloadToError(final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .downloaded(DocumentStatus.ERROR.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateDecodeToDone(final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .decoded(DocumentStatus.DONE.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateDecodeToError(final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .decoded(DocumentStatus.ERROR.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateAllDone(final String documentId, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(documentId)
                .downloaded(DocumentStatus.DONE.toValue())
                .decoded(DocumentStatus.DONE.toValue())
                .scrapedBs(DocumentStatus.DONE.toValue())
                .scrapedPl(DocumentStatus.DONE.toValue())
                .scrapedNumberOfShares(DocumentStatus.DONE.toValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateDocumentPeriod(
            final String documentId, final LocalDate documentPeriod, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(documentId)
                .documentPeriod(documentPeriod)
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateRemoved(final Document document, final LocalDateTime updatedAt) {
        return DocumentEntity.builder()
                .documentId(document.documentId())
                .removed(Flag.ON.getValue())
                .updatedAt(updatedAt)
                .build();
    }

    public static DocumentEntity ofUpdateSwitchFs(
            final FinancialStatementEnum fs,
            final String documentId,
            final DocumentStatus status,
            final String path,
            final LocalDateTime updatedAt) {
        return switch (fs) {
            case BALANCE_SHEET -> DocumentEntity.builder()
                    .documentId(documentId)
                    .scrapedBs(status.toValue())
                    .bsDocumentPath(path)
                    .updatedAt(updatedAt)
                    .build();
            case PROFIT_AND_LESS_STATEMENT -> DocumentEntity.builder()
                    .documentId(documentId)
                    .scrapedPl(status.toValue())
                    .plDocumentPath(path)
                    .updatedAt(updatedAt)
                    .build();
            case TOTAL_NUMBER_OF_SHARES -> DocumentEntity.builder()
                    .documentId(documentId)
                    .scrapedNumberOfShares(status.toValue())
                    .numberOfSharesDocumentPath(path)
                    .updatedAt(updatedAt)
                    .build();
            default -> throw new FundanalyzerRuntimeException();
        };
    }

    public Optional<String> getDocumentTypeCode() {
        return Optional.ofNullable(documentTypeCode);
    }

    public Optional<String> getEdinetCode() {
        return Optional.ofNullable(edinetCode);
    }

    public Optional<LocalDate> getDocumentPeriod() {
        return Optional.ofNullable(documentPeriod);
    }

    public Optional<String> getNumberOfSharesDocumentPath() {
        return Optional.ofNullable(numberOfSharesDocumentPath);
    }

    public Optional<String> getBsDocumentPath() {
        return Optional.ofNullable(bsDocumentPath);
    }

    public Optional<String> getPlDocumentPath() {
        return Optional.ofNullable(plDocumentPath);
    }
}
