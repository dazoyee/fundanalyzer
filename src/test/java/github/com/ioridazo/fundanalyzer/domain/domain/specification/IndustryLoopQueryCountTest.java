package github.com.ioridazo.fundanalyzer.domain.domain.specification;

import github.com.ioridazo.fundanalyzer.client.csv.bean.EdinetCsvResultBean;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.CompanyDao;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.IndustryDao;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.transaction.DocumentDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.IndustryEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.DocumentEntity;
import github.com.ioridazo.fundanalyzer.domain.value.EdinetDocument;
import github.com.ioridazo.fundanalyzer.domain.value.Document;
import github.com.ioridazo.fundanalyzer.web.model.DateInputData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ループの中から業種を引く箇所が、Spring のプロキシ（キャッシュ）越しでも
 * 件数に依存せず業種テーブルを 1 回以下しか読まないことを確かめる。
 */
@SpringJUnitConfig(IndustryLoopQueryCountTest.Config.class)
@TestPropertySource(properties = {
        "app.config.scraping.no-industry=銀行業",
        "app.config.analysis.net-asset-model-industry=銀行業",
        "app.config.scraping.document-type-code=120",
        "app.config.remove-document.document-type-code=140"
})
class IndustryLoopQueryCountTest {

    @Configuration
    @EnableCaching
    static class Config {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager();
        }

        @Bean
        IndustrySpecification industrySpecification(final IndustryDao industryDao) {
            return new IndustrySpecification(industryDao);
        }

        @Bean
        CompanySpecification companySpecification(
                final CompanyDao companyDao, final IndustrySpecification industry) {
            return new CompanySpecification(companyDao, industry);
        }

        @Bean
        DocumentSpecification documentSpecification(
                final DocumentDao documentDao,
                final IndustrySpecification industry,
                final CompanySpecification company,
                final EdinetDocumentSpecification edinetDocument,
                final AnalysisResultSpecification analysisResult) {
            return new DocumentSpecification(
                    documentDao, industry, company, edinetDocument, analysisResult);
        }
    }

    @MockitoBean
    private IndustryDao industryDao;
    @MockitoBean
    private CompanyDao companyDao;
    @MockitoBean
    private DocumentDao documentDao;
    @MockitoBean
    private EdinetDocumentSpecification edinetDocumentSpecification;
    @MockitoBean
    private AnalysisResultSpecification analysisResultSpecification;

    @Autowired
    private CacheManager cacheManager;
    @Autowired
    private CompanySpecification companySpecification;
    @Autowired
    private DocumentSpecification documentSpecification;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        Mockito.clearInvocations(industryDao, companyDao, documentDao);
        final LocalDateTime now = LocalDateTime.of(2021, 5, 8, 23, 37);
        when(industryDao.selectAll()).thenReturn(List.of(
                new IndustryEntity(1, "水産・農林業", null, null, null, now),
                new IndustryEntity(2, "銀行業", null, null, null, now)));
    }

    private static CompanyEntity company(final int i, final int industryId) {
        final LocalDateTime now = LocalDateTime.of(2021, 5, 8, 23, 37);
        return new CompanyEntity(String.format("%04d0", i), "テスト", industryId, "E" + i,
                "1", "1", 100, "12-31", "0", "0", "0", now, now);
    }

    @DisplayName("findTargetList : 書類の件数に依存せず、業種テーブルの取得は 1 回以下")
    @ParameterizedTest(name = "書類数={0}")
    @ValueSource(ints = {1, 300})
    void findTargetList(final int count) {
        final List<DocumentEntity> entities = IntStream.range(0, count)
                .mapToObj(i -> DocumentEntity.builder()
                        .documentId("D" + i).documentTypeCode("120").edinetCode("E" + i)
                        .submitDate(LocalDate.of(2026, 11, 27))
                        .downloaded("0").decoded("0").scrapedNumberOfShares("0")
                        .scrapedBs("0").scrapedPl("0").removed("0").build())
                .toList();
        when(documentDao.selectByTypeAndSubmitDate(any(), any())).thenReturn(entities);
        when(edinetDocumentSpecification.inquiryLimitedEdinetDocument(anyString()))
                .thenReturn(Mockito.mock(EdinetDocument.class));
        IntStream.range(0, count).forEach(i ->
                when(companyDao.selectByEdinetCode("E" + i)).thenReturn(Optional.of(company(i, 1))));

        final List<Document> actual = documentSpecification.findTargetList(
                DateInputData.of(LocalDate.of(2026, 11, 27)));

        verify(industryDao, atMost(1)).selectAll();
        assertEquals(count, actual.size());
    }

    @DisplayName("findFavoriteCompanies : 件数に依存せず、業種テーブルの取得は 1 回以下")
    @ParameterizedTest(name = "件数={0}")
    @ValueSource(ints = {1, 300})
    void findFavoriteCompanies(final int count) {
        when(companyDao.selectByFavorite()).thenReturn(
                IntStream.range(0, count).mapToObj(i -> company(i, 1)).toList());

        final List<?> actual = companySpecification.findFavoriteCompanies();

        verify(industryDao, atMost(1)).selectAll();
        assertEquals(count, actual.size());
    }

    @DisplayName("upsert : 件数に依存せず、業種テーブルの取得は 1 回以下")
    @ParameterizedTest(name = "件数={0}")
    @ValueSource(ints = {1, 300})
    void upsert(final int count) {
        final List<EdinetCsvResultBean> beans = IntStream.range(0, count).mapToObj(i -> {
            final EdinetCsvResultBean bean = new EdinetCsvResultBean();
            bean.setEdinetCode("E" + i);
            bean.setIndustry("水産・農林業");
            bean.setSecuritiesCode("");
            bean.setSettlementDate("");
            return bean;
        }).toList();
        when(companyDao.selectByEdinetCode(anyString())).thenReturn(Optional.empty());

        companySpecification.upsert(beans);

        verify(industryDao, atMost(1)).selectAll();
        assertTrue(count > 0);
    }
}
