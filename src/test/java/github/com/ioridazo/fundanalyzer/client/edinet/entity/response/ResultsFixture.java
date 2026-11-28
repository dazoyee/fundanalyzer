package github.com.ioridazo.fundanalyzer.client.edinet.entity.response;

/**
 * テスト用に、検証に使う項目だけを指定して {@link Results} を組み立てる。
 */
public final class ResultsFixture {

    private ResultsFixture() {
    }

    public static Results of(
            final String docId,
            final String edinetCode,
            final String docTypeCode,
            final String periodEnd,
            final String parentDocID) {
        return new Results(
                null, docId, edinetCode, null, null, null, null, null, null,
                docTypeCode, null, periodEnd, null, null, null, null, null, null,
                parentDocID, null, null, null, null, null, null, null, null);
    }
}
