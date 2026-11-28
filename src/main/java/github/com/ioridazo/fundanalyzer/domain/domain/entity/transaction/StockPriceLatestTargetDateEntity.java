package github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction;

import org.seasar.doma.Entity;

import java.time.LocalDate;

@Entity(immutable = true)
public record StockPriceLatestTargetDateEntity(

        String companyCode,

        LocalDate targetDate
) {
}
