package github.com.ioridazo.fundanalyzer.domain.domain.dao.master;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.ScrapingKeywordEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class ScrapingKeywordDaoTest {

    @Autowired
    private ScrapingKeywordDao scrapingKeywordDao;

    @DisplayName("selectByFinancialStatementId : マイグレーション投入済みのキーワードが全列付きで取得できる")
    @Test
    void select() {
        final List<ScrapingKeywordEntity> actual = scrapingKeywordDao.selectByFinancialStatementId("1");

        assertFalse(actual.isEmpty());
        actual.forEach(e -> {
            assertNotNull(e.id());
            assertNotNull(e.keyword());
            assertNotNull(e.getPriority());
            assertNotNull(e.getRemarks());
        });
    }
}
