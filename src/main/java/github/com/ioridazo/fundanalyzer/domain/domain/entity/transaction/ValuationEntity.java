package github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction;

import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.GeneratedValue;
import org.seasar.doma.GenerationType;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

@Entity(immutable = true)
@Table(name = "valuation")
public record ValuationEntity(

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Integer id,

        String companyCode,

        LocalDate submitDate,

        LocalDate targetDate,

        Integer stockPriceId,

        BigDecimal stockPrice,

        Integer investmentIndicatorId,

        BigDecimal grahamIndex,

        Long daySinceSubmitDate,

        BigDecimal differenceFromSubmitDate,

        BigDecimal submitDateRatio,

        BigDecimal discountValue,

        BigDecimal discountRate,

        Integer analysisResultId,

        @Column(updatable = false)
        LocalDateTime createdAt
) {

    public static ValuationEntity of(
            final String companyCode,
            final LocalDate submitDate,
            final LocalDate targetDate,
            final Integer stockPriceId,
            final BigDecimal stockPrice,
            final Integer investmentIndicatorId,
            final BigDecimal grahamIndex,
            final Long monthSinceSubmitDate,
            final BigDecimal differenceFromSubmitDate,
            final BigDecimal submitDateRatio,
            final BigDecimal discountValue,
            final BigDecimal discountRate,
            final Integer analysisResultId,
            final LocalDateTime nowLocalDateTime) {
        return new ValuationEntity(
                null,
                companyCode,
                submitDate,
                targetDate,
                stockPriceId,
                stockPrice,
                investmentIndicatorId,
                grahamIndex,
                monthSinceSubmitDate,
                differenceFromSubmitDate,
                submitDateRatio,
                discountValue,
                discountRate,
                analysisResultId,
                nowLocalDateTime
        );
    }

    public Optional<Integer> getStockPriceId() {
        return Optional.ofNullable(stockPriceId);
    }

    public Optional<Integer> getInvestmentIndicatorId() {
        return Optional.ofNullable(investmentIndicatorId);
    }

    public Optional<BigDecimal> getGrahamIndex() {
        return Optional.ofNullable(grahamIndex);
    }
}
