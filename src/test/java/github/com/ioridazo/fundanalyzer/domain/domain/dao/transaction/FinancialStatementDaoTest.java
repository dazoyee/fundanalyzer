package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.CompanyDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentTypeCode;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.FinancialStatementEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.QuarterType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class FinancialStatementDaoTest {

    private static final LocalDate SUBMIT_DATE = LocalDate.parse("2026-03-25");
    private static final LocalDate PERIOD_END = LocalDate.parse("2026-03-31");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");

    @Autowired
    private CompanyDao companyDao;
    @Autowired
    private DocumentDao documentDao;
    @Autowired
    private FinancialStatementDao financialStatementDao;

    @DisplayName("insert/select : 生成キーが Result の entity に入り、検索 3 種で全列が取得できる")
    @Test
    void insertSelect() {
        companyDao.insert(CompanyEntity.ofSqlForeignKey("E99993", "テスト", CREATED_AT));
        documentDao.insert(DocumentEntity.builder()
                .documentId("fs000001").edinetCode("E99993").submitDate(SUBMIT_DATE).build());

        final FinancialStatementEntity inserted = financialStatementDao.insert(FinancialStatementEntity.of(
                null, "E99993", "1", "11", LocalDate.parse("2025-04-01"), PERIOD_END, 123L,
                DocumentTypeCode.DTC_120, QuarterType.QT_OTHER, SUBMIT_DATE, "fs000001", "0", CREATED_AT
        )).getEntity();

        assertNotNull(inserted.id());
        assertTrue(inserted.getCompanyCode().isEmpty());
        assertEquals(123L, inserted.getValue().orElseThrow());

        final FinancialStatementEntity found = financialStatementDao
                .selectByUniqueKey("fs000001", "1", "11").orElseThrow();
        assertEquals(inserted, found);
        assertEquals("E99993", found.edinetCode());
        assertEquals("1", found.financialStatementId());
        assertEquals("11", found.subjectId());
        assertEquals(PERIOD_END, found.periodEnd());
        assertEquals(DocumentTypeCode.DTC_120.toValue(), found.documentTypeCode());
        assertEquals("0", found.createdType());
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(1, financialStatementDao.selectByCode("E99993").size());
        assertEquals(1, financialStatementDao.selectByCodeAndPeriod(
                "E99993", PERIOD_END, DocumentTypeCode.DTC_120.toValue(), SUBMIT_DATE).size());
    }
}
