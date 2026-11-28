package github.com.ioridazo.fundanalyzer.domain.value;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.CompanyEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.Consolidated;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.master.ListCategories;

import java.util.Objects;

/**
 * @param code           証券コード
 * @param companyName    銘柄名
 * @param industryId     業種ID
 * @param industryName   業種名
 * @param edinetCode     EDINETコード
 * @param listCategories 上場区分
 * @param consolidated   連結の有無
 * @param capitalStock   資本金
 * @param settlementDate 決算日
 */
public record Company(

        String code,

        String companyName,

        Integer industryId,

        String industryName,

        String edinetCode,

        ListCategories listCategories,

        Consolidated consolidated,

        Integer capitalStock,

        String settlementDate,

        boolean favorite,

        boolean star,

        boolean lived
) {

    public static Company of(final CompanyEntity entity, final String industryName) {
        return new Company(
                entity.getCode().orElse(null),
                entity.companyName(),
                entity.industryId(),
                industryName,
                entity.edinetCode(),
                ListCategories.fromValue(entity.listCategories()),
                Consolidated.fromValue(entity.consolidated()),
                entity.capitalStock(),
                entity.settlementDate(),
                Objects.equals(entity.favorite(), "1"),
                Objects.equals(entity.star(), "1"),
                Objects.equals(entity.removed(), "0")
        );
    }

    public String getCode4() {
        return code.substring(0, 4);
    }
}
