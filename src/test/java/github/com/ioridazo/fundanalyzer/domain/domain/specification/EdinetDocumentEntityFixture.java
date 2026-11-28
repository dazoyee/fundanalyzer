package github.com.ioridazo.fundanalyzer.domain.domain.specification;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.EdinetDocumentEntity;

/**
 * テストで検証に使う項目だけを指定して {@link EdinetDocumentEntity} を組み立てる。
 */
final class EdinetDocumentEntityFixture {

    private EdinetDocumentEntityFixture() {
    }

    static EdinetDocumentEntity of(
            final String docId, final String periodStart, final String periodEnd, final String parentDocId) {
        return new EdinetDocumentEntity(
                null, docId, null, null, null, null, null, null, null, null,
                periodStart, periodEnd, null, null, null, null, null, null,
                parentDocId, null, null, null, null, null, null, null, null, null);
    }
}
