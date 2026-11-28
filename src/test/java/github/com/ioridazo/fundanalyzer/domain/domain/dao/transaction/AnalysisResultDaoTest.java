package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.AnalysisResultEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentTypeCode;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.QuarterType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class AnalysisResultDaoTest {

    private static final LocalDate SUBMIT_DATE = LocalDate.parse("2026-03-25");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");

    @Autowired
    private DocumentDao documentDao;
    @Autowired
    private AnalysisResultDao analysisResultDao;

    @DisplayName("insert/select/updateCorporateValueAndRimValue : 生成キーが Result の entity に入り、検索・更新が通る")
    @Test
    void insertSelectUpdate() {
        documentDao.insert(DocumentEntity.builder().documentId("ar000001").submitDate(SUBMIT_DATE).build());

        final AnalysisResultEntity inserted = analysisResultDao.insert(AnalysisResultEntity.of(
                "99994", LocalDate.parse("2026-03-31"), BigDecimal.valueOf(1000), null,
                DocumentTypeCode.DTC_120, QuarterType.QT_OTHER, SUBMIT_DATE, "ar000001", CREATED_AT
        )).getEntity();

        assertNotNull(inserted.id());
        final AnalysisResultEntity found = analysisResultDao.selectByDocumentId("ar000001").orElseThrow();
        assertEquals(inserted.id(), found.id());
        assertEquals("99994", found.companyCode());
        assertEquals(LocalDate.parse("2026-03-31"), found.documentPeriod());
        assertEquals(1000.0, found.corporateValue().doubleValue(), 0.001);
        assertTrue(found.getRimValue().isEmpty());
        assertEquals(DocumentTypeCode.DTC_120.toValue(), found.documentTypeCode());
        assertEquals(SUBMIT_DATE, found.submitDate());
        assertEquals("ar000001", found.documentId());
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(found, analysisResultDao.selectById(inserted.id()).orElseThrow());
        assertEquals(1, analysisResultDao.selectByIds(java.util.List.of(inserted.id())).size());

        assertEquals(1, analysisResultDao.updateCorporateValueAndRimValue(
                inserted.id(), BigDecimal.valueOf(1300), BigDecimal.valueOf(50)));

        final AnalysisResultEntity after = analysisResultDao.selectById(inserted.id()).orElseThrow();
        assertEquals(1300.0, after.corporateValue().doubleValue(), 0.001);
        assertEquals(50.0, after.getRimValue().orElseThrow().doubleValue(), 0.001);
    }
}
