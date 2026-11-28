package github.com.ioridazo.fundanalyzer.domain.domain.dao.view;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.view.CorporateViewBean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class CorporateViewDaoTest {

    private static final String CODE = "9996";
    private static final String TYPE = "120";
    private static final LocalDate SUBMIT_DATE = LocalDate.parse("2098-03-25");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");
    private static final LocalDateTime UPDATED_AT = LocalDateTime.parse("2026-07-21T09:00:00");

    @Autowired
    private CorporateViewDao corporateViewDao;

    @DisplayName("insert/select/update : 複合キーで登録・検索・更新でき、Optional getter が値と空を返し分ける")
    @Test
    void insertSelectUpdate() {
        corporateViewDao.insert(bean(BigDecimal.valueOf(1000), CREATED_AT, CREATED_AT));

        final CorporateViewBean found = corporateViewDao.selectByCodeAndType(CODE, TYPE).orElseThrow();
        assertEquals(CODE, found.code());
        assertEquals("テスト", found.name());
        assertEquals(TYPE, found.latestDocumentTypeCode());
        assertEquals(SUBMIT_DATE, found.getSubmitDate().orElseThrow());
        assertEquals(1000.0, found.getLatestCorporateValue().orElseThrow().doubleValue(), 0.001);
        assertEquals(1000.0, found.latestCorporateValue().doubleValue(), 0.001);
        assertTrue(found.getGrahamIndex().isEmpty());
        assertTrue(found.getPer().isEmpty());
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(1, corporateViewDao.selectByCode(CODE).size());
        assertEquals(1, corporateViewDao.selectBySubmitDate(SUBMIT_DATE).size());
        assertTrue(corporateViewDao.selectAll().stream().anyMatch(b -> CODE.equals(b.code())));

        corporateViewDao.update(bean(BigDecimal.valueOf(2000), UPDATED_AT, UPDATED_AT));

        final CorporateViewBean after = corporateViewDao.selectByCodeAndType(CODE, TYPE).orElseThrow();
        assertEquals(2000.0, after.getLatestCorporateValue().orElseThrow().doubleValue(), 0.001);
        assertEquals(CREATED_AT, after.createdAt());
        assertEquals(UPDATED_AT, after.updatedAt());
    }

    private static CorporateViewBean bean(
            final BigDecimal latestCorporateValue, final LocalDateTime createdAt, final LocalDateTime updatedAt) {
        final CorporateViewBean empty = CorporateViewBean.of();
        return new CorporateViewBean(
                CODE, "テスト", SUBMIT_DATE, TYPE, latestCorporateValue,
                empty.threeAverageCorporateValue(), empty.threeStandardDeviation(), empty.threeCoefficientOfVariation(),
                empty.fiveAverageCorporateValue(), empty.fiveStandardDeviation(), empty.fiveCoefficientOfVariation(),
                empty.tenAverageCorporateValue(), empty.tenStandardDeviation(), empty.tenCoefficientOfVariation(),
                empty.allAverageCorporateValue(), empty.allStandardDeviation(), empty.allCoefficientOfVariation(),
                empty.averageStockPrice(), empty.importDate(), empty.latestStockPrice(),
                empty.threeDiscountValue(), empty.threeDiscountRate(), empty.fiveDiscountValue(), empty.fiveDiscountRate(),
                empty.tenDiscountValue(), empty.tenDiscountRate(), empty.allDiscountValue(), empty.allDiscountRate(),
                empty.countYear(), empty.forecastStock(), empty.priceCorporateValueRatio(),
                empty.per(), empty.pbr(), empty.bps(), empty.eps(), empty.roe(), empty.roa(), empty.grahamIndex(),
                createdAt, updatedAt);
    }
}
