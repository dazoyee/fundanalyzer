package github.com.ioridazo.fundanalyzer.domain.interactor;

import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.BsSubjectDao;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.CompanyDao;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.IndustryDao;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.PlSubjectDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.IndustryEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.CompanySpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.IndustrySpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.SubjectSpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.ValuationSpecification;
import github.com.ioridazo.fundanalyzer.domain.domain.specification.ViewSpecification;
import github.com.ioridazo.fundanalyzer.domain.usecase.ViewValuationUseCase;
import github.com.ioridazo.fundanalyzer.domain.value.BsSubject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * キャッシュ（プロキシ）経由で呼ばれたときに、全社の走査や全件の再計算が繰り返されないことを確かめる。
 */
@SpringJUnitConfig(GrahamZScoreCacheTest.Config.class)
@TestPropertySource(properties = {
        "app.config.scraping.no-industry=銀行業",
        "app.config.analysis.net-asset-model-industry=銀行業",
        "app.config.view.analysis.ranking-exclude-days=90"
})
class GrahamZScoreCacheTest {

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
        CompanySpecification companySpecification(final CompanyDao companyDao, final IndustrySpecification industry) {
            return new CompanySpecification(companyDao, industry);
        }

        @Bean
        SubjectSpecification subjectSpecification(final BsSubjectDao bsSubjectDao, final PlSubjectDao plSubjectDao) {
            return new SubjectSpecification(bsSubjectDao, plSubjectDao);
        }

        @Bean
        ViewValuationInteractor viewValuationInteractor(
                final CompanySpecification companySpecification,
                final ValuationSpecification valuationSpecification,
                final ViewSpecification viewSpecification) {
            return new ViewValuationInteractor(companySpecification, valuationSpecification, viewSpecification);
        }
    }

    @Autowired
    private CacheManager cacheManager;
    @MockitoBean
    private CompanyDao companyDao;
    @MockitoBean
    private IndustryDao industryDao;
    @MockitoBean
    private BsSubjectDao bsSubjectDao;
    @MockitoBean
    private PlSubjectDao plSubjectDao;
    @MockitoBean
    private ViewSpecification viewSpecification;
    @MockitoBean
    private ValuationSpecification valuationSpecification;
    @Autowired
    private CompanySpecification companySpecification;
    @Autowired
    private SubjectSpecification subjectSpecification;
    @Autowired
    private ViewValuationUseCase viewValuationInteractor;

    @BeforeEach
    void setUp() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        Mockito.clearInvocations(companyDao, industryDao, bsSubjectDao, viewSpecification);
        final LocalDateTime now = LocalDateTime.of(2021, 5, 8, 23, 37);
        when(industryDao.selectAll()).thenReturn(List.of(
                new IndustryEntity(1, "水産・農林業", null, null, null, now),
                new IndustryEntity(2, "銀行業", null, null, null, now)));
        when(companyDao.selectByCodeIsNotNull()).thenReturn(List.of(
                new CompanyEntity("12340", "A", 1, "E1", "1", "1", 100, "12-31", "0", "0", "0", now, now)));
        when(viewSpecification.findAllCompanyValuationView()).thenReturn(List.of());
    }

    @DisplayName("industryIdByCode4・targetCode4Set : 同じメソッドを繰り返し呼んでも、対象企業の取得はメソッドごとに 1 回")
    @Test
    void targetCompanyMapsAreReused() {
        final var first = companySpecification.industryIdByCode4();
        companySpecification.targetCode4Set();
        companySpecification.industryIdByCode4();
        companySpecification.targetCode4Set();

        // 2 つのメソッドは内部で inquiryAllTargetCompanies を同一クラス内から呼ぶため、取得はメソッドごとに 1 回
        verify(companyDao, times(2)).selectByCodeIsNotNull();
        assertEquals(1, first.get("1234"));
    }

    @DisplayName("findGrahamIndustryZScore : 2 回呼んでも評価ビューの取得は 1 回")
    @Test
    void grahamZScoreIsReused() {
        viewValuationInteractor.findGrahamIndustryZScore();
        viewValuationInteractor.findGrahamIndustryZScore();

        verify(viewSpecification, times(1)).findAllCompanyValuationView();
    }

    @DisplayName("findBsSubjectList : 同じ科目を繰り返し引いても科目テーブルの取得は 1 回")
    @Test
    void subjectListIsReused() {
        when(bsSubjectDao.selectAll()).thenReturn(List.of());

        subjectSpecification.findBsSubjectList(BsSubject.BsEnum.TOTAL_ASSETS);
        subjectSpecification.findBsSubjectList(BsSubject.BsEnum.TOTAL_ASSETS);
        subjectSpecification.findBsSubjectList(BsSubject.BsEnum.TOTAL_ASSETS);

        verify(bsSubjectDao, times(1)).selectAll();
    }
}
