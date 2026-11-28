package github.com.ioridazo.fundanalyzer.domain.domain.dao.master;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.IndustryEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class IndustryDaoTest {

    @Autowired
    private IndustryDao industryDao;

    @DisplayName("insert : 生成キーが Result の entity に入り、係数列は DB 既定値になり selectAll で取得できる")
    @Test
    void insertAndSelectAll() {
        final LocalDateTime now = LocalDateTime.parse("2026-07-20T09:00:00");

        final IndustryEntity inserted = industryDao.insert(IndustryEntity.of("テスト業種", now)).getEntity();

        assertNotNull(inserted.id());
        assertEquals("テスト業種", inserted.name());
        final IndustryEntity actual = industryDao.selectAll().stream()
                .filter(e -> inserted.id().equals(e.id()))
                .findFirst()
                .orElseThrow();
        assertEquals("テスト業種", actual.name());
        assertEquals(now, actual.createdAt());
        assertNotNull(actual.operatingProfitWeight());
        assertTrue(actual.costOfEquity().signum() > 0);
    }
}
