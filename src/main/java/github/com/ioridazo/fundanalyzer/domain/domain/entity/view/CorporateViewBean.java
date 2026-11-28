package github.com.ioridazo.fundanalyzer.domain.domain.entity.view;

import github.com.ioridazo.fundanalyzer.web.view.model.corporate.CorporateViewModel;
import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Entity(immutable = true)
@Table(name = "corporate_view")
public record CorporateViewBean(

        // 証券コード
        @Id
        String code,

        // 会社名
        String name,

        // 提出日
        LocalDate submitDate,

        // 最新書類種別コード
        @Id
        String latestDocumentTypeCode,

        // 最新企業価値
        BigDecimal latestCorporateValue,

        // 3年平均企業価値
        BigDecimal threeAverageCorporateValue,

        // 3年標準偏差
        BigDecimal threeStandardDeviation,

        // 3年変動係数
        BigDecimal threeCoefficientOfVariation,

        // 5年平均企業価値
        BigDecimal fiveAverageCorporateValue,

        // 5年標準偏差
        BigDecimal fiveStandardDeviation,

        // 5年変動係数
        BigDecimal fiveCoefficientOfVariation,

        // 10年平均企業価値
        BigDecimal tenAverageCorporateValue,

        // 10年標準偏差
        BigDecimal tenStandardDeviation,

        // 10年変動係数
        BigDecimal tenCoefficientOfVariation,

        // 全て平均企業価値
        BigDecimal allAverageCorporateValue,

        // 全て標準偏差
        BigDecimal allStandardDeviation,

        // 全て変動係数
        BigDecimal allCoefficientOfVariation,

        // 提出日株価平均
        BigDecimal averageStockPrice,

        // 株価取得日
        LocalDate importDate,

        // 最新株価
        BigDecimal latestStockPrice,

        // 3年割安値
        BigDecimal threeDiscountValue,

        // 3年割安度
        BigDecimal threeDiscountRate,

        // 5年割安値
        BigDecimal fiveDiscountValue,

        // 5年割安度
        BigDecimal fiveDiscountRate,

        // 10年割安値
        BigDecimal tenDiscountValue,

        // 10年割安度
        BigDecimal tenDiscountRate,

        // 全割安値
        BigDecimal allDiscountValue,

        // 全割安度
        BigDecimal allDiscountRate,

        // 対象年カウント
        BigDecimal countYear,

        // みんかぶ株価予想
        BigDecimal forecastStock,

        // 株価企業価値率
        BigDecimal priceCorporateValueRatio,

        // PER
        BigDecimal per,

        // PBR
        BigDecimal pbr,

        // BPS
        BigDecimal bps,

        // EPS
        BigDecimal eps,

        // ROE
        BigDecimal roe,

        // ROA
        BigDecimal roa,

        // グレアム指数
        BigDecimal grahamIndex,

        @Column(updatable = false)
        LocalDateTime createdAt,

        LocalDateTime updatedAt
) {

    public static CorporateViewBean of() {
        return new CorporateViewBean(
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    public static CorporateViewBean of(final CorporateViewModel viewModel, final LocalDateTime nowLocalDateTime) {
        return new CorporateViewBean(
                viewModel.getCode(),
                viewModel.getName(),
                viewModel.getSubmitDate(),
                viewModel.getLatestDocumentTypeCode(),
                viewModel.getLatestCorporateValue(),
                viewModel.getThreeAverageCorporateValue(),
                viewModel.getThreeStandardDeviation(),
                viewModel.getThreeCoefficientOfVariation(),
                viewModel.getFiveAverageCorporateValue(),
                viewModel.getFiveStandardDeviation(),
                viewModel.getFiveCoefficientOfVariation(),
                viewModel.getTenAverageCorporateValue(),
                viewModel.getTenStandardDeviation(),
                viewModel.getTenCoefficientOfVariation(),
                viewModel.getAllAverageCorporateValue(),
                viewModel.getAllStandardDeviation(),
                viewModel.getAllCoefficientOfVariation(),
                viewModel.getAverageStockPrice(),
                viewModel.getImportDate(),
                viewModel.getLatestStockPrice(),
                viewModel.getThreeDiscountValue(),
                viewModel.getThreeDiscountRate(),
                viewModel.getFiveDiscountValue(),
                viewModel.getFiveDiscountRate(),
                viewModel.getTenDiscountValue(),
                viewModel.getTenDiscountRate(),
                viewModel.getAllDiscountValue(),
                viewModel.getAllDiscountRate(),
                viewModel.getCountYear(),
                viewModel.getForecastStock(),
                viewModel.getPriceCorporateValueRatio(),
                viewModel.getPer(),
                viewModel.getPbr(),
                viewModel.getBps(),
                viewModel.getEps(),
                viewModel.getRoe(),
                viewModel.getRoa(),
                viewModel.getGrahamIndex(),
                nowLocalDateTime,
                nowLocalDateTime
        );
    }

    public Optional<LocalDate> getSubmitDate() {
        return Optional.ofNullable(submitDate);
    }

    public Optional<BigDecimal> getLatestCorporateValue() {
        return Optional.ofNullable(latestCorporateValue);
    }

    public Optional<BigDecimal> getThreeAverageCorporateValue() {
        return Optional.ofNullable(threeAverageCorporateValue);
    }

    public Optional<BigDecimal> getThreeStandardDeviation() {
        return Optional.ofNullable(threeStandardDeviation);
    }

    public Optional<BigDecimal> getThreeCoefficientOfVariation() {
        return Optional.ofNullable(threeCoefficientOfVariation);
    }

    public Optional<BigDecimal> getFiveAverageCorporateValue() {
        return Optional.ofNullable(fiveAverageCorporateValue);
    }

    public Optional<BigDecimal> getFiveStandardDeviation() {
        return Optional.ofNullable(fiveStandardDeviation);
    }

    public Optional<BigDecimal> getFiveCoefficientOfVariation() {
        return Optional.ofNullable(fiveCoefficientOfVariation);
    }

    public Optional<BigDecimal> getTenAverageCorporateValue() {
        return Optional.ofNullable(tenAverageCorporateValue);
    }

    public Optional<BigDecimal> getTenStandardDeviation() {
        return Optional.ofNullable(tenStandardDeviation);
    }

    public Optional<BigDecimal> getTenCoefficientOfVariation() {
        return Optional.ofNullable(tenCoefficientOfVariation);
    }

    public Optional<BigDecimal> getAllAverageCorporateValue() {
        return Optional.ofNullable(allAverageCorporateValue);
    }

    public Optional<BigDecimal> getAllStandardDeviation() {
        return Optional.ofNullable(allStandardDeviation);
    }

    public Optional<BigDecimal> getAllCoefficientOfVariation() {
        return Optional.ofNullable(allCoefficientOfVariation);
    }

    public Optional<BigDecimal> getAverageStockPrice() {
        return Optional.ofNullable(averageStockPrice);
    }

    public Optional<LocalDate> getImportDate() {
        return Optional.ofNullable(importDate);
    }

    public Optional<BigDecimal> getLatestStockPrice() {
        return Optional.ofNullable(latestStockPrice);
    }

    public Optional<BigDecimal> getThreeDiscountValue() {
        return Optional.ofNullable(threeDiscountValue);
    }

    public Optional<BigDecimal> getThreeDiscountRate() {
        return Optional.ofNullable(threeDiscountRate);
    }

    public Optional<BigDecimal> getFiveDiscountValue() {
        return Optional.ofNullable(fiveDiscountValue);
    }

    public Optional<BigDecimal> getFiveDiscountRate() {
        return Optional.ofNullable(fiveDiscountRate);
    }

    public Optional<BigDecimal> getTenDiscountValue() {
        return Optional.ofNullable(tenDiscountValue);
    }

    public Optional<BigDecimal> getTenDiscountRate() {
        return Optional.ofNullable(tenDiscountRate);
    }

    public Optional<BigDecimal> getAllDiscountValue() {
        return Optional.ofNullable(allDiscountValue);
    }

    public Optional<BigDecimal> getAllDiscountRate() {
        return Optional.ofNullable(allDiscountRate);
    }

    public Optional<BigDecimal> getCountYear() {
        return Optional.ofNullable(countYear);
    }

    public Optional<BigDecimal> getForecastStock() {
        return Optional.ofNullable(forecastStock);
    }

    public Optional<BigDecimal> getPriceCorporateValueRatio() {
        return Optional.ofNullable(priceCorporateValueRatio);
    }

    public Optional<BigDecimal> getPer() {
        return Optional.ofNullable(per);
    }

    public Optional<BigDecimal> getPbr() {
        return Optional.ofNullable(pbr);
    }

    public Optional<BigDecimal> getBps() {
        return Optional.ofNullable(bps);
    }

    public Optional<BigDecimal> getEps() {
        return Optional.ofNullable(eps);
    }

    public Optional<BigDecimal> getRoe() {
        return Optional.ofNullable(roe);
    }

    public Optional<BigDecimal> getRoa() {
        return Optional.ofNullable(roa);
    }

    public Optional<BigDecimal> getGrahamIndex() {
        return Optional.ofNullable(grahamIndex);
    }
}
