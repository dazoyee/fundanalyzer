package github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.EdinetDocumentEntity;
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
class EdinetDocumentDaoTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-07-20T09:00:00");

    @Autowired
    private EdinetDocumentDao edinetDocumentDao;

    @DisplayName("insert/select : 生成キーが Result の entity に入り、全列と Optional getter が取得できる")
    @Test
    void insertSelect() {
        final EdinetDocumentEntity inserted = edinetDocumentDao.insert(new EdinetDocumentEntity(
                null, "S9999999", "E99999", "99999", "1234567890123", "提出者", null, "010", "030000", "120",
                "2025-04-01", null, "2098-03-25 09:00", "有価証券報告書", null, null, null, null,
                null, "2098-03-25 09:01", "0", "0", "0", "1", "1", "0", "0", CREATED_AT)).getEntity();

        assertNotNull(inserted.id());
        final EdinetDocumentEntity found = edinetDocumentDao.selectByDocId("S9999999").orElseThrow();
        assertEquals(inserted.id(), found.id());
        assertEquals("S9999999", found.docId());
        assertEquals("E99999", found.getEdinetCode().orElseThrow());
        assertEquals("120", found.docTypeCode());
        assertEquals("2025-04-01", found.getPeriodStart().orElseThrow());
        assertTrue(found.getPeriodEnd().isEmpty());
        assertEquals("2098-03-25 09:00", found.submitDateTime());
        assertEquals("有価証券報告書", found.getDocDescription().orElseThrow());
        assertTrue(found.getParentDocId().isEmpty());
        assertEquals("提出者", found.filerName());
        assertEquals("1", found.xbrlFlag());
        assertEquals(CREATED_AT, found.createdAt());
        assertEquals(1, edinetDocumentDao.selectBySubmitDate("2098-03-25").size());
        assertEquals(1, edinetDocumentDao.count("2098-03-25"));
    }
}
