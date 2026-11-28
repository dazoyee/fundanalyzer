package github.com.ioridazo.fundanalyzer.domain.domain.dao.master;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.value.Company;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class CompanyDaoTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");
    private static final LocalDateTime UPDATED_AT = LocalDateTime.parse("2026-07-21T09:00:00");

    @Autowired
    private CompanyDao companyDao;

    @DisplayName("insert/select/update : 登録・検索・excludeNull 更新が全列で通り、createdAt は更新されない")
    @Test
    void insertSelectUpdate() {
        final CompanyEntity entity = new CompanyEntity(
                "99997", "テスト株式会社", 40, "E99997", "0", "0", 1000, "0331", "0", "0", "0", CREATED_AT, CREATED_AT);

        companyDao.insert(entity);

        final CompanyEntity byEdinet = companyDao.selectByEdinetCode("E99997").orElseThrow();
        assertEquals(entity, byEdinet);
        assertEquals("99997", byEdinet.getCode().orElseThrow());
        assertEquals("99997", companyDao.selectByCode("99997").orElseThrow().code());
        assertTrue(companyDao.selectByCodeIsNotNull().stream().anyMatch(c -> "E99997".equals(c.edinetCode())));
        assertTrue(companyDao.maxUpdatedAt().isPresent());

        // お気に入りを反転（excludeNull のため他の列は変わらない）
        companyDao.update(CompanyEntity.ofUpdateFavorite(Company.of(byEdinet, "その他"), UPDATED_AT));

        final CompanyEntity after = companyDao.selectByEdinetCode("E99997").orElseThrow();
        assertEquals("1", after.favorite());
        assertEquals("テスト株式会社", after.companyName());
        assertEquals(UPDATED_AT, after.updatedAt());
        assertEquals(CREATED_AT, after.createdAt());
        assertTrue(companyDao.selectByFavorite().stream().anyMatch(c -> "E99997".equals(c.edinetCode())));
    }
}
