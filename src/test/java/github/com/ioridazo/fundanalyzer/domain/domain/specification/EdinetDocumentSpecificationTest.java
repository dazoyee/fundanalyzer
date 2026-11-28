package github.com.ioridazo.fundanalyzer.domain.domain.specification;

import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.EdinetResponse;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.Results;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.ResultsFixture;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction.EdinetDocumentDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.EdinetDocumentEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EdinetDocumentSpecificationTest {

    private EdinetDocumentDao edinetDocumentDao;

    private EdinetDocumentSpecification edinetDocumentSpecification;

    @BeforeEach
    void setUp() {
        edinetDocumentDao = Mockito.mock(EdinetDocumentDao.class);

        edinetDocumentSpecification = Mockito.spy(new EdinetDocumentSpecification(edinetDocumentDao));
    }

    @Nested
    class parsePeriod {

        String documentId = "documentId";

        @DisplayName("parsePeriod : periodが存在するときはそのまま返却する")
        @Test
        void period_isPresent() {
            var edinetDocument = new EdinetDocumentEntity();
            edinetDocument.setPeriodStart("2020-01-01");
            edinetDocument.setPeriodEnd("2020-12-31");

            when(edinetDocumentDao.selectByDocId(documentId)).thenReturn(Optional.of(edinetDocument));

            var actual = edinetDocumentSpecification.parsePeriod(documentId);

            assertEquals(LocalDate.parse("2020-01-01"), actual.getPeriodStart().orElseThrow());
            assertEquals(LocalDate.parse("2020-12-31"), actual.getPeriodEnd().orElseThrow());
        }

        @DisplayName("parsePeriod : periodが存在しないときは親書類から生成する")
        @Test
        void parentDocId_isPresent() {
            var edinetDocument = new EdinetDocumentEntity();
            edinetDocument.setParentDocId("docId");
            var parentEdinetDocument = new EdinetDocumentEntity();
            parentEdinetDocument.setPeriodStart("2020-01-01");
            parentEdinetDocument.setPeriodEnd("2020-12-31");

            when(edinetDocumentDao.selectByDocId(documentId)).thenReturn(Optional.of(edinetDocument));
            when(edinetDocumentDao.selectByDocId("docId")).thenReturn(Optional.of(parentEdinetDocument));

            var actual = edinetDocumentSpecification.parsePeriod(documentId);

            assertEquals(LocalDate.parse("2020-01-01"), actual.getPeriodStart().orElseThrow());
            assertEquals(LocalDate.parse("2020-12-31"), actual.getPeriodEnd().orElseThrow());

        }

        @DisplayName("parsePeriod : 親書類にも存在しないときはnullの意をこめて1970-01-01にする（手パッチ対象）")
        @Test
        void parentDocId_isPresent_period_isEmpty() {
            var edinetDocument = new EdinetDocumentEntity();
            edinetDocument.setParentDocId("docId");
            var parentEdinetDocument = new EdinetDocumentEntity();

            when(edinetDocumentDao.selectByDocId(documentId)).thenReturn(Optional.of(edinetDocument));
            when(edinetDocumentDao.selectByDocId("docId")).thenReturn(Optional.of(parentEdinetDocument));

            var actual = edinetDocumentSpecification.parsePeriod(documentId);

            assertEquals(LocalDate.EPOCH, actual.getPeriodStart().orElseThrow());
            assertEquals(LocalDate.EPOCH, actual.getPeriodEnd().orElseThrow());

        }

        @DisplayName("parsePeriod : periodも親書類も存在しないときはnullの意をこめて1970-01-01にする（手パッチ対象）")
        @Test
        void parentDocId_isEmpty() {
            var edinetDocument = new EdinetDocumentEntity();
            edinetDocument.setParentDocId("docId");

            when(edinetDocumentDao.selectByDocId(documentId)).thenReturn(Optional.of(edinetDocument));

            var actual = edinetDocumentSpecification.parsePeriod(documentId);

            assertEquals(LocalDate.EPOCH, actual.getPeriodStart().orElseThrow());
            assertEquals(LocalDate.EPOCH, actual.getPeriodEnd().orElseThrow());
        }

        @DisplayName("parsePeriod : periodも親書類も存在しないときはnullの意をこめて1970-01-01にする（手パッチ対象）")
        @Test
        void all_empty() {
            var actual = edinetDocumentSpecification.parsePeriod(documentId);

            assertEquals(LocalDate.EPOCH, actual.getPeriodStart().orElseThrow());
            assertEquals(LocalDate.EPOCH, actual.getPeriodEnd().orElseThrow());
        }

        @DisplayName("parsePeriod : period_start/period_end/parent_doc_id がすべて空でも EPOCH を返す")
        @Test
        void null_parentDocId_and_periods_returns_epoch() {
            var edinetDocument = new EdinetDocumentEntity();

            when(edinetDocumentDao.selectByDocId(documentId)).thenReturn(Optional.of(edinetDocument));

            assertDoesNotThrow(() -> {
                var actual = edinetDocumentSpecification.parsePeriod(documentId);
                assertEquals(LocalDate.EPOCH, actual.getPeriodStart().orElseThrow());
                assertEquals(LocalDate.EPOCH, actual.getPeriodEnd().orElseThrow());
            });
        }
    }

    @Nested
    class insert {

        String documentId = "documentId";
        LocalDate submitDate = LocalDate.parse("2021-09-21");

        @DisplayName("insert : データベースに存在しなければ登録する")
        @Test
        void _insert() {
            var results = ResultsFixture.of(documentId, null, null, null, null);
            var edinetResponse = new EdinetResponse(null, List.of(results));

            when(edinetDocumentDao.selectBySubmitDate(submitDate.toString())).thenReturn(List.of());

            assertDoesNotThrow(() -> edinetDocumentSpecification.insert(submitDate, edinetResponse));
            verify(edinetDocumentDao, times(1)).insert(any());
        }

        @DisplayName("insert : データベースに存在すれば登録しない")
        @Test
        void not_insert() {
            var results = ResultsFixture.of(documentId, null, null, null, null);
            var edinetResponse = new EdinetResponse(null, List.of(results));

            var edinetDocument = new EdinetDocumentEntity();
            edinetDocument.setDocId(documentId);

            when(edinetDocumentDao.selectBySubmitDate(submitDate.toString())).thenReturn(List.of(edinetDocument));

            assertDoesNotThrow(() -> edinetDocumentSpecification.insert(submitDate, edinetResponse));
            verify(edinetDocumentDao, times(0)).insert(any());
        }
    }
}
