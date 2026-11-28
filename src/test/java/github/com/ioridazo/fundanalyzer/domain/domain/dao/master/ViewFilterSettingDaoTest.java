package github.com.ioridazo.fundanalyzer.domain.domain.dao.master;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.ViewFilterSettingEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@Transactional
class ViewFilterSettingDaoTest {

    @Autowired
    private ViewFilterSettingDao viewFilterSettingDao;

    @DisplayName("update : null の列は更新対象から外れ、指定した列だけ更新される")
    @Test
    void updateExcludesNull() {
        final ViewFilterSettingEntity before = viewFilterSettingDao.selectOne();
        assertNotNull(before);
        final LocalDateTime now = LocalDateTime.parse("2026-07-20T09:00:00");

        final ViewFilterSettingEntity updated = viewFilterSettingDao.update(new ViewFilterSettingEntity(
                before.id(), BigDecimal.valueOf(77), null, null, null, null, now)).getEntity();

        assertEquals(before.id(), updated.id());
        final ViewFilterSettingEntity after = viewFilterSettingDao.selectOne();
        assertEquals(0, BigDecimal.valueOf(77).compareTo(after.discountRate()));
        assertEquals(now, after.updatedAt());
        assertEquals(before.corporateSize(), after.corporateSize());
        assertEquals(0, before.coefficientOfVariation().compareTo(after.coefficientOfVariation()));
    }
}
