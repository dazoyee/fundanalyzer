package github.com.ioridazo.fundanalyzer.domain.domain.dao.view;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.view.EdinetListViewBean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class EdinetListViewDaoTest {

    @Autowired
    private EdinetListViewDao edinetListViewDao;

    @DisplayName("insert/update/selectBySubmitDate : 登録・検索・更新（createdAt は更新対象外）")
    @Test
    void insertSelectUpdate() {
        final LocalDate submitDate = LocalDate.parse("2099-01-02");
        final LocalDateTime created = LocalDateTime.parse("2026-07-20T09:00:00");
        final LocalDateTime updated = LocalDateTime.parse("2026-07-21T09:00:00");

        final EdinetListViewBean inserted = edinetListViewDao.insert(
                EdinetListViewBean.of(submitDate, 10, 8, 5, 3, "n", "c", 2, created)).getEntity();
        assertEquals(submitDate, inserted.submitDate());

        final EdinetListViewBean found = edinetListViewDao.selectBySubmitDate(submitDate).orElseThrow();
        assertEquals(10L, found.countAll());
        assertEquals(2L, found.countNotTarget());
        assertEquals("n", found.notAnalyzedId());

        edinetListViewDao.update(EdinetListViewBean.of(submitDate, 20, 8, 5, 3, "n", "c", 2, updated));

        final EdinetListViewBean after = edinetListViewDao.selectBySubmitDate(submitDate).orElseThrow();
        assertEquals(20L, after.countAll());
        assertEquals(created, after.createdAt());
        assertEquals(updated, after.updatedAt());
        assertTrue(edinetListViewDao.selectAll().stream().anyMatch(e -> submitDate.equals(e.submitDate())));
    }
}
