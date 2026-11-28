package github.com.ioridazo.fundanalyzer.domain.value;

import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.MinkabuEntity;
import github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction.StockPriceEntity;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public record Stock(
        Company company,
        // 提出日株価平均
        BigDecimal averageStockPrice,
        // 株価取得日
        LocalDate importDate,
        // 最新株価
        BigDecimal latestStockPrice,
        // 最新予想株価
        BigDecimal latestForecastStock,
        List<StockPriceEntity> stockPriceEntityList,
        List<MinkabuEntity> minkabuEntityList
) {

    public static Stock of(
            final Company company,
            final BigDecimal averageStockPrice,
            final LocalDate importDate,
            final BigDecimal latestStockPrice,
            final BigDecimal latestForecastStock,
            final List<StockPriceEntity> stockPriceEntityList,
            final List<MinkabuEntity> minkabuEntityList) {
        return new Stock(company, averageStockPrice, importDate, latestStockPrice, latestForecastStock,
                stockPriceEntityList, minkabuEntityList);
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

    public Optional<BigDecimal> getLatestForecastStock() {
        return Optional.ofNullable(latestForecastStock);
    }
}
