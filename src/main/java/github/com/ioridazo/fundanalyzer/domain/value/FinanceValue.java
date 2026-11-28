package github.com.ioridazo.fundanalyzer.domain.value;

import java.util.Optional;

public record FinanceValue(
        // 流動資産合計
        Long totalCurrentAssets,
        // 投資その他の資産合計
        Long totalInvestmentsAndOtherAssets,
        // 総資産
        Long totalAssets,
        // 流動負債合計
        Long totalCurrentLiabilities,
        // 固定負債合計
        Long totalFixedLiabilities,
        // 新株予約権
        Long subscriptionWarrant,
        // 純資産
        Long netAssets,
        // 営業利益
        Long operatingProfit,
        // 経常利益
        Long ordinaryIncome,
        // 当期純利益
        Long netIncome,
        // 株式総数
        Long numberOfShares
) {

    public static FinanceValue of(
            final Long totalCurrentAssets,
            final Long totalInvestmentsAndOtherAssets,
            final Long totalAssets,
            final Long totalCurrentLiabilities,
            final Long totalFixedLiabilities,
            final Long subscriptionWarrant,
            final Long netAssets,
            final Long operatingProfit,
            final Long ordinaryIncome,
            final Long netIncome,
            final Long numberOfShares) {
        return new FinanceValue(totalCurrentAssets, totalInvestmentsAndOtherAssets, totalAssets, totalCurrentLiabilities, totalFixedLiabilities, subscriptionWarrant, netAssets, operatingProfit, ordinaryIncome, netIncome, numberOfShares);
    }

    public Optional<Long> getTotalCurrentAssets() {
        return Optional.ofNullable(totalCurrentAssets);
    }

    public Optional<Long> getTotalInvestmentsAndOtherAssets() {
        return Optional.ofNullable(totalInvestmentsAndOtherAssets);
    }

    public Optional<Long> getTotalAssets() {
        return Optional.ofNullable(totalAssets);
    }

    public Optional<Long> getTotalCurrentLiabilities() {
        return Optional.ofNullable(totalCurrentLiabilities);
    }

    public Optional<Long> getTotalFixedLiabilities() {
        return Optional.ofNullable(totalFixedLiabilities);
    }

    public Optional<Long> getSubscriptionWarrant() {
        return Optional.ofNullable(subscriptionWarrant);
    }

    public Optional<Long> getNetAssets() {
        return Optional.ofNullable(netAssets);
    }

    public Optional<Long> getOperatingProfit() {
        return Optional.ofNullable(operatingProfit);
    }

    public Optional<Long> getOrdinaryIncome() {
        return Optional.ofNullable(ordinaryIncome);
    }

    public Optional<Long> getNetIncome() {
        return Optional.ofNullable(netIncome);
    }

    public Optional<Long> getNumberOfShares() {
        return Optional.ofNullable(numberOfShares);
    }
}
