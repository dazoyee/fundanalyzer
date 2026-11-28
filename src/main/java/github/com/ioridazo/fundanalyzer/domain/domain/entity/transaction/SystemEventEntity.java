package github.com.ioridazo.fundanalyzer.domain.domain.entity.transaction;

import org.seasar.doma.Entity;
import org.seasar.doma.GeneratedValue;
import org.seasar.doma.GenerationType;
import org.seasar.doma.Id;
import org.seasar.doma.Table;

import java.time.LocalDateTime;

@Entity(immutable = true)
@Table(name = "system_event")
public record SystemEventEntity(

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        Long id,

        String eventType,

        String source,

        String message,

        LocalDateTime occurredAt
) {

    public static SystemEventEntity of(
            final SystemEventType eventType,
            final String source,
            final String message,
            final LocalDateTime occurredAt) {
        return new SystemEventEntity(null, eventType.toValue(), source, message, occurredAt);
    }

    public SystemEventType getEventTypeEnum() {
        return SystemEventType.fromValue(eventType);
    }
}
