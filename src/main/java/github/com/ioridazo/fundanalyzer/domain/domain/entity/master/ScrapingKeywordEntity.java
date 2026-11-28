package github.com.ioridazo.fundanalyzer.domain.domain.entity.master;

import org.seasar.doma.Column;
import org.seasar.doma.Entity;
import org.seasar.doma.GeneratedValue;
import org.seasar.doma.GenerationType;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.time.LocalDateTime;
import java.util.Optional;

@Entity(immutable = true)
@Table(name = "scraping_keyword")
public record ScrapingKeywordEntity(

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Integer id,

        String financialStatementId,

        String keyword,

        Integer priority,

        String remarks,

        @Column(updatable = false)
        LocalDateTime createdAt
) {

    public Optional<Integer> getPriority() {
        return Optional.ofNullable(priority);
    }

    public Optional<String> getRemarks() {
        return Optional.ofNullable(remarks);
    }
}
