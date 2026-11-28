package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.MinkabuEntity;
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
class MinkabuDaoTest {

    private static final LocalDate TARGET_DATE = LocalDate.parse("2026-07-20");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");

    @Autowired
    private MinkabuDao minkabuDao;

    @DisplayName("insert/select : 生成キーが Result の entity に入り、Optional getter が値と空を返し分ける")
    @Test
    void insertSelect() {
        final MinkabuEntity inserted = minkabuDao.insert(new MinkabuEntity(
                null, "99992", TARGET_DATE, 100.0, null, 120.0, null, null, CREATED_AT)).getEntity();

        assertNotNull(inserted.id());
        final MinkabuEntity found = minkabuDao.selectByCodeAndDate("99992", TARGET_DATE).orElseThrow();
        assertEquals(inserted.id(), found.id());
        assertEquals("99992", found.companyCode());
        assertEquals(TARGET_DATE, found.targetDate());
        assertEquals(100.0, found.getStockPrice().orElseThrow(), 0.001);
        assertEquals(100.0, found.stockPrice(), 0.001);
        assertTrue(found.getGoalsStock().isEmpty());
        assertEquals(120.0, found.getTheoreticalStock().orElseThrow(), 0.001);
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(1, minkabuDao.selectByCode("99992").size());
    }
}
