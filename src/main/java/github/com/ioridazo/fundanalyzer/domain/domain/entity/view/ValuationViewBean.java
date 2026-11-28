package github.com.ioridazo.fundanalyzer.domain.domain.entity.view;

import github.com.ioridazo.fundanalyzer.web.view.model.valuation.CompanyValuationViewModel;
import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Entity(immutable = true)
@Table(name = "valuation_view")
public record ValuationViewBean(

        // 証券コード
        @Id
        String code,

        // 会社名
        String name,

        // 対象日付
        LocalDate targetDate,

        // 株価終値
        BigDecimal stockPrice,

        // グレアム指数
        BigDecimal grahamIndex,

        // 割安値
        BigDecimal discountValue,

        // 割安度
        BigDecimal discountRate,

        // 提出日
        LocalDate submitDate,

        // 提出日の株価終値
        BigDecimal stockPriceOfSubmitDate,

        // 提出日からの日数
        Long daySinceSubmitDate,

        // 提出日との株価の差
        BigDecimal differenceFromSubmitDate,

        // 提出日との株価比率
        BigDecimal submitDateRatio,

        // 提出日のグレアム指数
        BigDecimal grahamIndexOfSubmitDate,

        // 企業価値
        BigDecimal corporateValue,

        // 予想配当利回り
        BigDecimal dividendYield,

        @Column(updatable = false)
        LocalDateTime createdAt,

        LocalDateTime updatedAt
) {

    public static ValuationViewBean of(final CompanyValuationViewModel viewModel, final LocalDateTime nowLocalDateTime) {
        return new ValuationViewBean(
                viewModel.code(),
                viewModel.name(),
                viewModel.targetDate(),
                viewModel.stockPrice(),
                viewModel.grahamIndex(),
                viewModel.discountValue(),
                viewModel.discountRate(),
                viewModel.submitDate(),
                viewModel.stockPriceOfSubmitDate(),
                viewModel.daySinceSubmitDate(),
                viewModel.differenceFromSubmitDate(),
                viewModel.submitDateRatio(),
                viewModel.grahamIndexOfSubmitDate(),
                viewModel.corporateValue(),
                viewModel.dividendYield(),
                nowLocalDateTime,
                nowLocalDateTime
        );
    }

    public Optional<BigDecimal> getGrahamIndex() {
        return Optional.ofNullable(grahamIndex);
    }

    public Optional<BigDecimal> getGrahamIndexOfSubmitDate() {
        return Optional.ofNullable(grahamIndexOfSubmitDate);
    }

    public Optional<BigDecimal> getDividendYield() {
        return Optional.ofNullable(dividendYield);
    }
}
