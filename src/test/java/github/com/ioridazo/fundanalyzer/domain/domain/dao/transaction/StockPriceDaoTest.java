package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.StockPriceEntity;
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
class StockPriceDaoTest {

    private static final String CODE = "99991";
    private static final LocalDate TARGET_DATE = LocalDate.parse("2099-07-20");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");
    private static final LocalDateTime UPDATED_AT = LocalDateTime.parse("2026-07-21T09:00:00");

    @Autowired
    private StockPriceDao stockPriceDao;

    @DisplayName("insert/select/update/delete : 生成キー・検索・excludeNull 更新・最新対象日の集計・削除が通る")
    @Test
    void insertSelectUpdateDelete() {
        final StockPriceEntity inserted = stockPriceDao.insert(new StockPriceEntity(
                null, CODE, TARGET_DATE, 1000.0, 990.0, null, null, 500, null, null, null, null, null, null, null,
                "1", CREATED_AT, CREATED_AT)).getEntity();

        assertNotNull(inserted.id());
        final StockPriceEntity found = stockPriceDao.selectByUniqueKey(CODE, TARGET_DATE, "1").orElseThrow();
        assertEquals(inserted.id(), found.id());
        assertEquals(CODE, found.companyCode());
        assertEquals(TARGET_DATE, found.targetDate());
        assertEquals(1000.0, found.stockPrice(), 0.001);
        assertEquals(990.0, found.getOpeningPrice().orElseThrow(), 0.001);
        assertTrue(found.getHighPrice().isEmpty());
        assertEquals(500, found.getVolume().orElseThrow());
        assertTrue(found.getPer().isEmpty());
        assertEquals("1", found.sourceOf());
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(1, stockPriceDao.selectByCodeAndDate(CODE, TARGET_DATE).size());
        assertEquals(1, stockPriceDao.selectByCode(CODE).size());
        assertEquals(TARGET_DATE, stockPriceDao.selectFirstByCodeFromDate(CODE, TARGET_DATE, TARGET_DATE.plusDays(1))
                .orElseThrow().targetDate());
        assertTrue(stockPriceDao.selectDistinctTargetDate().contains(TARGET_DATE));
        assertEquals(TARGET_DATE, stockPriceDao.selectMaxTargetDateBySource("1").orElseThrow());
        assertTrue(stockPriceDao.selectLatestTargetDateAll().stream()
                .anyMatch(e -> CODE.equals(e.companyCode()) && TARGET_DATE.equals(e.targetDate())));

        stockPriceDao.update(new StockPriceEntity(
                inserted.id(), null, null, 2000.0, null, null, null, null, null, null, null, null, null, null, null,
                null, null, UPDATED_AT));

        final StockPriceEntity after = stockPriceDao.selectByUniqueKey(CODE, TARGET_DATE, "1").orElseThrow();
        assertEquals(2000.0, after.stockPrice(), 0.001);
        assertEquals(990.0, after.getOpeningPrice().orElseThrow(), 0.001);
        assertEquals(CREATED_AT, after.createdAt());
        assertEquals(UPDATED_AT, after.updatedAt());

        assertEquals(1, stockPriceDao.delete(TARGET_DATE));
        assertTrue(stockPriceDao.selectByCode(CODE).isEmpty());
    }
}
