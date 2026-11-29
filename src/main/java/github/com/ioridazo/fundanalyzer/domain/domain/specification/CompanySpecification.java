package github.com.ioridazo.fundanalyzer.domain.domain.specification;

import github.com.ioridazo.fundanalyzer.client.csv.bean.EdinetCsvResultBean;
import github.com.ioridazo.fundanalyzer.client.edinet.entity.response.Results;
import github.com.ioridazo.fundanalyzer.client.log.Category;
import github.com.ioridazo.fundanalyzer.client.log.FundanalyzerLogClient;
import github.com.ioridazo.fundanalyzer.client.log.Process;
import github.com.ioridazo.fundanalyzer.domain.domain.dao.master.CompanyDao;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.IndustryEntity;
import github.com.ioridazo.fundanalyzer.domain.value.Company;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.text.MessageFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class CompanySpecification {

    private static final String CACHE_KEY_ALL_TARGET_COMPANIES = "allTargetCompanies";

    private static final Logger log = LogManager.getLogger(CompanySpecification.class);

    private final CompanyDao companyDao;
    private final IndustrySpecification industrySpecification;

    public CompanySpecification(
            final CompanyDao companyDao,
            final IndustrySpecification industrySpecification) {
        this.companyDao = companyDao;
        this.industrySpecification = industrySpecification;
    }

    LocalDateTime nowLocalDateTime() {
        return LocalDateTime.now();
    }

    /**
     * 企業情報を取得する
     *
     * @param edinetCode EDINETコード
     * @return 企業情報
     */
    public Optional<Company> findCompanyByEdinetCode(final String edinetCode) {
        return findCompanyByEdinetCode(
                edinetCode, industrySpecification.inquiryIndustryList());
    }

    /**
     * 企業情報を取得する(取得済みの業種情報を使う).
     *
     * @param edinetCode EDINETコード
     * @param industries 業種情報
     * @return 企業情報
     */
    public Optional<Company> findCompanyByEdinetCode(
            final String edinetCode, final List<IndustryEntity> industries) {
        return companyDao.selectByEdinetCode(edinetCode)
                .filter(entity -> entity.getCode().isPresent())
                .map(entity -> Company.of(entity,
                        industrySpecification.convertFromIdToName(
                                entity.industryId(), industries)));
    }

    /**
     * 企業情報を取得する
     *
     * @param code 企業コード
     * @return 企業情報
     */
    public Optional<Company> findCompanyByCode(final String code) {
        return companyDao.selectByCode(code)
                .map(entity -> Company.of(entity, industrySpecification.convertFromIdToName(entity.industryId())));
    }

    /**
     * 企業情報更新日時を取得する
     *
     * @return 企業情報更新日時
     */
    public Optional<String> findLastUpdateDateTime() {
        return companyDao.maxUpdatedAt().stream()
                .map(dateTime -> dateTime.format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")))
                .findFirst();
    }

    /**
     * お気に入りに企業情報リストを取得する
     *
     * @return 企業情報リスト
     */
    public List<Company> findFavoriteCompanies() {
        final List<IndustryEntity> industries =
                industrySpecification.inquiryIndustryList();
        return companyDao.selectByFavorite().stream()
                .filter(entity -> entity.getCode().isPresent())
                .map(entity -> Company.of(entity,
                        industrySpecification.convertFromIdToName(
                                entity.industryId(), industries)))
                .toList();
    }

    /**
     * 注目企業情報リストを取得する
     *
     * @return 企業情報リスト
     */
    public List<Company> findStarCompanies() {
        final List<IndustryEntity> industries =
                industrySpecification.inquiryIndustryList();
        return companyDao.selectByStar().stream()
                .filter(entity -> entity.getCode().isPresent())
                .map(entity -> Company.of(entity,
                        industrySpecification.convertFromIdToName(
                                entity.industryId(), industries)))
                .toList();
    }

    /**
     * 企業情報を登録する
     *
     * @param results EDINETレスポンス
     */
    public void insertIfNotExist(final Results results) {
        results.getEdinetCode().ifPresent(edinetCode -> {
            if (companyDao.selectByEdinetCode(edinetCode).isEmpty()) {
                companyDao.insert(CompanyEntity.ofSqlForeignKey(edinetCode, results.filerName(), nowLocalDateTime()));

                log.info(FundanalyzerLogClient.toSpecificationLogObject(
                        MessageFormat.format(
                                "企業情報が登録されていないため、仮情報を登録します。\tEDINETコード:{0}\t企業名:{1}",
                                edinetCode,
                                results.filerName()
                        ),
                        edinetCode,
                        Category.DOCUMENT,
                        Process.EDINET
                ));
            }
        });
    }

    /**
     * 企業情報を登録・更新する
     *
     * @param resultBeanList CSVリスト
     */
    public void upsert(final List<EdinetCsvResultBean> resultBeanList) {
        final List<IndustryEntity> industries =
                industrySpecification.inquiryIndustryList();
        resultBeanList.parallelStream().forEach(resultBean -> {
                    if (isPresent(resultBean.getEdinetCode())) {
                        companyDao.update(CompanyEntity.ofUpdate(
                                industrySpecification.convertFromNameToId(
                                        resultBean.getIndustry(), industries),
                                resultBean,
                                nowLocalDateTime()
                        ));
                    } else {
                        companyDao.insert(CompanyEntity.ofInsert(
                                industrySpecification.convertFromNameToId(
                                        resultBean.getIndustry(), industries),
                                resultBean,
                                nowLocalDateTime()
                        ));
                    }
                }
        );
    }

    /**
     * お気に入りを更新する
     *
     * @param company 企業情報
     * @return お気に入りに更新したか
     */
    public boolean updateFavorite(final Company company) {
        companyDao.update(CompanyEntity.ofUpdateFavorite(company, nowLocalDateTime()));
        return !company.favorite();
    }

    /**
     * 注目を更新する
     *
     * @param company 企業情報
     * @return 注目に更新したか
     */
    public boolean updateStar(final Company company) {
        companyDao.update(CompanyEntity.ofUpdateStar(company, nowLocalDateTime()));
        return !company.star();
    }

    /**
     * 除外フラグを有効にする
     *
     * @param company 企業情報
     */
    public void updateRemoved(final Company company) {
        companyDao.update(CompanyEntity.ofUpdateRemoved(company, nowLocalDateTime()));
    }

    /**
     * 処理対象となる企業情報リストを取得する
     * <ul>
     *    <li>キャッシュがあるときはキャッシュから取得する<li/>
     *    <li>キャッシュがないときはデータベースから取得する<li/>
     * </>
     *
     * @return 企業情報リスト
     */
    @Cacheable(CACHE_KEY_ALL_TARGET_COMPANIES)
    public List<Company> inquiryAllTargetCompanies() {
        return findAllTargetCompanies();
    }

    /**
     * 処理対象企業から 4 桁コード→業種ID のマップを構築する。
     *
     * <p>同一の 4 桁コードを持つ企業が複数存在する場合は、{@link #inquiryAllTargetCompanies()} の走査順で
     * 最初に現れた企業の業種IDを採用する。
     *
     * @return 4桁コード→業種ID
     */
    @Cacheable("industryIdByCode4")
    public Map<String, Integer> industryIdByCode4() {
        return inquiryAllTargetCompanies().stream()
                .collect(Collectors.toMap(Company::getCode4, Company::industryId, (existing, ignored) -> existing));
    }

    @Cacheable("targetCode4Set")
    public Set<String> targetCode4Set() {
        return inquiryAllTargetCompanies().stream()
                .map(Company::getCode4)
                .collect(Collectors.toSet());
    }

    @CachePut(CACHE_KEY_ALL_TARGET_COMPANIES)
    public List<Company> findAllTargetCompanies() {
        // 業種情報は全社の走査の前に 1 回だけ取得し、ループでは取得済みの一覧を使う
        final List<IndustryEntity> industries =
                industrySpecification.inquiryIndustryList();
        return companyDao.selectByCodeIsNotNull().stream()
                .map(entity -> Company.of(
                        entity,
                        industrySpecification.convertFromIdToName(
                                entity.industryId(), industries)))
                .filter(Company::lived)
                .filter(company -> industrySpecification.isTarget(
                        company.industryId(), industries))
                .toList();
    }

    /**
     * 企業がデータベースに存在するか
     *
     * @param edinetCode EDINETコード
     * @return boolean
     */
    private boolean isPresent(final String edinetCode) {
        return companyDao.selectByEdinetCode(edinetCode).isPresent();
    }
}
