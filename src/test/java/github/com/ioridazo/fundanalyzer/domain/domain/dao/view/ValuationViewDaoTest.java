package github.com.ioridazo.fundanalyzer.domain.domain.dao.view;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.view.ValuationViewBean;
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
class ValuationViewDaoTest {

    private static final String CODE = "9995";
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");
    private static final LocalDateTime UPDATED_AT = LocalDateTime.parse("2026-07-21T09:00:00");

    @Autowired
    private ValuationViewDao valuationViewDao;

    @DisplayName("insert/select/update : 登録・検索・更新でき、Optional getter が値と空を返し分ける")
    @Test
    void insertSelectUpdate() {
        valuationViewDao.insert(bean(BigDecimal.valueOf(500), CREATED_AT, CREATED_AT));

        final ValuationViewBean found = valuationViewDao.selectByCode(CODE).orElseThrow();
        assertEquals("テスト", found.name());
        assertEquals(LocalDate.parse("2026-04-01"), found.targetDate());
        assertEquals(500.0, found.stockPrice().doubleValue(), 0.001);
        assertEquals(7L, found.daySinceSubmitDate());
        assertEquals(3.0, found.getGrahamIndex().orElseThrow().doubleValue(), 0.001);
        assertTrue(found.getGrahamIndexOfSubmitDate().isEmpty());
        assertTrue(found.getDividendYield().isEmpty());
        assertTrue(valuationViewDao.selectAll().stream().anyMatch(b -> CODE.equals(b.code())));

        valuationViewDao.update(bean(BigDecimal.valueOf(600), UPDATED_AT, UPDATED_AT));

        final ValuationViewBean after = valuationViewDao.selectByCode(CODE).orElseThrow();
        assertEquals(600.0, after.stockPrice().doubleValue(), 0.001);
        assertEquals(CREATED_AT, after.createdAt());
        assertEquals(UPDATED_AT, after.updatedAt());
    }

    private static ValuationViewBean bean(
            final BigDecimal stockPrice, final LocalDateTime createdAt, final LocalDateTime updatedAt) {
        return new ValuationViewBean(
                CODE, "テスト", LocalDate.parse("2026-04-01"), stockPrice, BigDecimal.valueOf(3),
                BigDecimal.valueOf(100), BigDecimal.valueOf(2), LocalDate.parse("2026-03-25"),
                BigDecimal.valueOf(480), 7L, BigDecimal.valueOf(20), BigDecimal.valueOf(1),
                null, BigDecimal.valueOf(900), null, createdAt, updatedAt);
    }
}
