package github.com.ioridazo.fundanalyzer.domain.domain.dao.master;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.PlSubjectEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class PlSubjectDaoTest {

    @Autowired
    private PlSubjectDao plSubjectDao;

    @DisplayName("selectAll : マイグレーション投入済みの科目が全列付きで取得できる")
    @Test
    void selectAll() {
        final List<PlSubjectEntity> actual = plSubjectDao.selectAll();

        assertFalse(actual.isEmpty());
        actual.forEach(e -> {
            assertNotNull(e.id());
            assertNotNull(e.name());
        });
    }
}
