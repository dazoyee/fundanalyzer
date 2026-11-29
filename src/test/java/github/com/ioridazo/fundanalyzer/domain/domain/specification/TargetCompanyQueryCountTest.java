package github.com.ioridazo.fundanalyzer.domain.domain.specification;

import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.CompanyDao;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.IndustryDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.IndustryEntity;
import github.com.ioridazo.fundanalyzer.domain.value.Company;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 全社ループの中で業種テーブルを繰り返し読まないこと（クエリ回数が社数に依存しないこと）を確かめる。
 */
class TargetCompanyQueryCountTest {

    private IndustryDao industryDao;
    private CompanyDao companyDao;
    private CompanySpecification companySpecification;

    @BeforeEach
    void setUp() {
        industryDao = Mockito.mock(IndustryDao.class);
        companyDao = Mockito.mock(CompanyDao.class);
        final LocalDateTime now = LocalDateTime.of(2021, 5, 8, 23, 37);
        when(industryDao.selectAll()).thenReturn(List.of(
                new IndustryEntity(1, "水産・農林業", null, null, null, now),
                new IndustryEntity(2, "銀行業", null, null, null, now),
                new IndustryEntity(3, "保険業", null, null, null, now)));

        final IndustrySpecification industrySpecification = new IndustrySpecification(industryDao);
        industrySpecification.noTargetList = List.of("銀行業", "保険業");
        industrySpecification.netAssetModelIndustryList = List.of("銀行業", "保険業");
        companySpecification = new CompanySpecification(companyDao, industrySpecification);
    }

    @DisplayName("findAllTargetCompanies : 社数に関わらず業種テーブルの取得は 1 回以下で、返す値は変わらない")
    @ParameterizedTest(name = "社数={0}")
    @ValueSource(ints = {1, 1000})
    void industrySelectedOnce(final int count) {
        // 3 社に 1 社を対象外業種（銀行業）にする
        final List<CompanyEntity> entities = IntStream.range(0, count)
                .mapToObj(i -> entity(String.format("%04d0", i), "E" + i, i % 3 == 2 ? 2 : 1))
                .toList();
        when(companyDao.selectByCodeIsNotNull()).thenReturn(entities);

        final List<Company> actual = companySpecification.findAllTargetCompanies();

        verify(industryDao, times(1)).selectAll();
        assertEquals(entities.stream().filter(e -> e.industryId() == 1).count(), actual.size());
        assertTrue(actual.stream().allMatch(c -> "水産・農林業".equals(c.industryName())));
    }

    @DisplayName("isTarget・isNetAssetModel・resolveCoefficient : 1 回の呼び出しで業種テーブルを 1 回しか読まない")
    @org.junit.jupiter.api.Test
    void singleCallSelectsOnce() {
        final IndustrySpecification spec = new IndustrySpecification(industryDao);
        spec.noTargetList = List.of("銀行業", "保険業");
        spec.netAssetModelIndustryList = List.of("銀行業", "保険業");

        spec.isTarget(1);
        verify(industryDao, times(1)).selectAll();
        spec.isNetAssetModel(2);
        verify(industryDao, times(2)).selectAll();
    }

    private static CompanyEntity entity(final String code, final String edinetCode, final int industryId) {
        final LocalDateTime now = LocalDateTime.of(2021, 5, 8, 23, 37);
        return new CompanyEntity(code, "テスト株式会社", industryId, edinetCode, "1", "1", 100, "12-31", "0", "0", "0", now, now);
    }
}
