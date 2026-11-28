package github.com.ioridazo.fundanalyzer.domain.domain.entity.master;

import github.com.ioridazo.fundanalyzer.client.csv.bean.EdinetCsvResultBean;
import github.com.ioridazo.fundanalyzer.domain.value.Company;
import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.time.LocalDateTime;
import java.util.Optional;

@Entity(immutable = true)
@Table(name = "company")
public record CompanyEntity(

        // 証券コード
        String code,

        // 銘柄名
        String companyName,

        // 業種
        Integer industryId,

        // EDINETコード
        @Id
        String edinetCode,

        // 上場区分
        String listCategories,

        // 連結の有無
        String consolidated,

        // 資本金
        Integer capitalStock,

        // 決算日
        String settlementDate,

        // お気に入り
        String favorite,

        // 除外フラグ
        String removed,

        // 注目
        String star,

        // 登録日
        @Column(updatable = false)
        LocalDateTime createdAt,

        // 更新日
        LocalDateTime updatedAt
) {

    public Optional<String> getCode() {
        return Optional.ofNullable(code);
    }

    public static CompanyEntity ofUpdateFavorite(final Company company, final LocalDateTime updatedAt) {
        return new CompanyEntity(
                null,
                null,
                null,
                company.edinetCode(),
                null,
                null,
                null,
                null,
                company.favorite() ? "0" : "1",   // 反転させるだけ
                null,
                null,
                null,
                updatedAt
        );
    }

    public static CompanyEntity ofUpdateStar(final Company company, final LocalDateTime updatedAt) {
        return new CompanyEntity(
                null,
                null,
                null,
                company.edinetCode(),
                null,
                null,
                null,
                null,
                null,
                null,
                company.star() ? "0" : "1",   // 反転させるだけ
                null,
                updatedAt
        );
    }

    public static CompanyEntity ofUpdateRemoved(final Company company, final LocalDateTime updatedAt) {
        return new CompanyEntity(
                null,
                null,
                null,
                company.edinetCode(),
                null,
                null,
                null,
                null,
                null,
                "1",
                null,
                null,
                updatedAt
        );
    }

    public static CompanyEntity ofInsert(
            final Integer industryId,
            final EdinetCsvResultBean resultBean,
            final LocalDateTime createdAt) {
        return new CompanyEntity(
                resultBean.getSecuritiesCode().isBlank() ? null : resultBean.getSecuritiesCode(),
                resultBean.getSubmitterName(),
                industryId,
                resultBean.getEdinetCode(),
                ListCategories.fromName(resultBean.getListCategories()).toValue(),
                Consolidated.fromName(resultBean.getConsolidated()).toValue(),
                resultBean.getCapitalStock(),
                resultBean.getSettlementDate().isBlank() ? null : resultBean.getSettlementDate(),
                "0",
                "0",
                "0",
                createdAt,
                createdAt
        );
    }

    public static CompanyEntity ofUpdate(
            final Integer industryId,
            final EdinetCsvResultBean resultBean,
            final LocalDateTime createdAt) {
        return new CompanyEntity(
                resultBean.getSecuritiesCode().isBlank() ? null : resultBean.getSecuritiesCode(),
                resultBean.getSubmitterName(),
                industryId,
                resultBean.getEdinetCode(),
                ListCategories.fromName(resultBean.getListCategories()).toValue(),
                Consolidated.fromName(resultBean.getConsolidated()).toValue(),
                resultBean.getCapitalStock(),
                resultBean.getSettlementDate().isBlank() ? null : resultBean.getSettlementDate(),
                null,
                null,
                null,
                createdAt,
                createdAt
        );
    }

    private static final int OTHER_INDUSTRY_ID = 40;

    public static CompanyEntity ofSqlForeignKey(
            final String edinetCode,
            final String companyName,
            final LocalDateTime createdAt) {
        return new CompanyEntity(
                null,
                companyName,
                OTHER_INDUSTRY_ID,
                edinetCode,
                null,
                null,
                null,
                null,
                "0",
                "0",
                "0",
                createdAt,
                createdAt
        );
    }
}
