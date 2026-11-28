package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.AnalysisResultEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentTypeCode;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.QuarterType;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.ValuationEntity;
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
class ValuationDaoTest {

    private static final String COMPANY_CODE = "99998";
    private static final LocalDate SUBMIT_DATE = LocalDate.parse("2026-03-25");
    private static final LocalDate TARGET_DATE = LocalDate.parse("2026-04-01");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");

    @Autowired
    private DocumentDao documentDao;
    @Autowired
    private AnalysisResultDao analysisResultDao;
    @Autowired
    private ValuationDao valuationDao;

    @DisplayName("insert/select/updateGrahamIndexById : 生成キーが Result の entity に入り、検索・更新が全列で通る")
    @Test
    void insertSelectUpdate() {
        final String documentId = "vd000001";
        documentDao.insert(DocumentEntity.builder().documentId(documentId).submitDate(SUBMIT_DATE).build());
        final Integer analysisResultId = analysisResultDao.insert(AnalysisResultEntity.of(
                COMPANY_CODE, SUBMIT_DATE, BigDecimal.valueOf(1000), null,
                DocumentTypeCode.DTC_120, QuarterType.QT_OTHER, SUBMIT_DATE, documentId, CREATED_AT
        )).getEntity().id();

        final ValuationEntity inserted = valuationDao.insert(ValuationEntity.of(
                COMPANY_CODE, SUBMIT_DATE, TARGET_DATE,
                null, BigDecimal.valueOf(200), null, null,
                7L, BigDecimal.valueOf(5), BigDecimal.valueOf(2), BigDecimal.valueOf(800), BigDecimal.valueOf(5),
                analysisResultId, CREATED_AT
        )).getEntity();

        assertNotNull(inserted.id());
        assertEquals(COMPANY_CODE, inserted.companyCode());
        assertEquals(analysisResultId, inserted.analysisResultId());
        assertTrue(inserted.getStockPriceId().isEmpty());
        assertTrue(inserted.getGrahamIndex().isEmpty());

        final ValuationEntity found = valuationDao.selectByUnique(COMPANY_CODE, TARGET_DATE, SUBMIT_DATE).orElseThrow();
        assertEquals(inserted.id(), found.id());
        assertEquals(SUBMIT_DATE, found.submitDate());
        assertEquals(TARGET_DATE, found.targetDate());
        assertEquals(7L, found.daySinceSubmitDate());
        assertEquals(0, BigDecimal.valueOf(200).compareTo(found.stockPrice()));
        assertEquals(CREATED_AT, found.createdAt());
        assertTrue(found.getInvestmentIndicatorId().isEmpty());
        assertEquals(1, valuationDao.selectByCode(COMPANY_CODE).size());
        assertEquals(1, valuationDao.selectByCodeAndSubmitDate(COMPANY_CODE, SUBMIT_DATE).size());
        assertTrue(valuationDao.selectAll().stream().anyMatch(v -> inserted.id().equals(v.id())));

        assertEquals(1, valuationDao.updateGrahamIndexById(inserted.id(), BigDecimal.valueOf(12)));

        final ValuationEntity after = valuationDao.selectByUnique(COMPANY_CODE, TARGET_DATE, SUBMIT_DATE).orElseThrow();
        assertEquals(12.0, after.getGrahamIndex().orElseThrow().doubleValue(), 0.001);
        assertEquals(CREATED_AT, after.createdAt());
    }
}
