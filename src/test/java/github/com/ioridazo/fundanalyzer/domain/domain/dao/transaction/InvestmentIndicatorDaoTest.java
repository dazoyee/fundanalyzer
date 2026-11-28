package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.AnalysisResultEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentTypeCode;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.InvestmentIndicatorEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.QuarterType;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.StockPriceEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * investment_indicator への書き込み DAO は無いため、行は JDBC で投入し、参照系 DAO の写像を確かめる。
 */
@SpringBootTest
@Transactional
class InvestmentIndicatorDaoTest {

    private static final String CODE = "99990";
    private static final LocalDate TARGET_DATE = LocalDate.parse("2026-04-01");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");

    @Autowired
    private DocumentDao documentDao;
    @Autowired
    private AnalysisResultDao analysisResultDao;
    @Autowired
    private StockPriceDao stockPriceDao;
    @Autowired
    private InvestmentIndicatorDao investmentIndicatorDao;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DisplayName("select : 全列が写像され、Optional getter が値と空を返し分ける")
    @Test
    void select() {
        documentDao.insert(DocumentEntity.builder()
                .documentId("ii000001").submitDate(LocalDate.parse("2026-03-25")).build());
        final Integer analysisResultId = analysisResultDao.insert(AnalysisResultEntity.of(
                CODE, LocalDate.parse("2026-03-31"), BigDecimal.valueOf(1000), null,
                DocumentTypeCode.DTC_120, QuarterType.QT_OTHER, LocalDate.parse("2026-03-25"), "ii000001", CREATED_AT
        )).getEntity().id();
        final Integer stockId = stockPriceDao.insert(new StockPriceEntity(
                null, CODE, TARGET_DATE, 1000.0, null, null, null, null, null, null, null, null, null, null, null,
                "1", CREATED_AT, CREATED_AT)).getEntity().id();
        jdbcTemplate.update(
                "insert into investment_indicator (stock_id, analysis_result_id, company_code, target_date, "
                + "price_corporate_value_ratio, per, graham_index, document_id, created_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                stockId, analysisResultId, CODE, TARGET_DATE, 1.5, 12.5, 3.5, "ii000001", CREATED_AT);

        final InvestmentIndicatorEntity found = investmentIndicatorDao
                .selectByCodeAndTargetDate(CODE, TARGET_DATE).orElseThrow();

        assertEquals(stockId, found.stockId());
        assertEquals(analysisResultId, found.analysisResultId());
        assertEquals(CODE, found.companyCode());
        assertEquals(TARGET_DATE, found.targetDate());
        assertEquals(1.5, found.priceCorporateValueRatio().doubleValue(), 0.001);
        assertEquals(12.5, found.getPer().orElseThrow().doubleValue(), 0.001);
        assertTrue(found.getPbr().isEmpty());
        assertEquals(3.5, found.getGrahamIndex().orElseThrow().doubleValue(), 0.001);
        assertEquals("ii000001", found.documentId());
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(1, investmentIndicatorDao.selectByCode(CODE).size());
        assertEquals(1, investmentIndicatorDao.selectByAnalysisResultId(analysisResultId).size());
    }
}
