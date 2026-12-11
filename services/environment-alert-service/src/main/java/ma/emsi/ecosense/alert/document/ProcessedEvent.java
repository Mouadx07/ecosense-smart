package ma.emsi.ecosense.alert.document;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("processed_events")
public class ProcessedEvent {

	@Id
	private UUID eventId;

	@Indexed(name = "processedAt_1", expireAfter = "7d")
	private Instant processedAt;

	protected ProcessedEvent() {
	}

	public ProcessedEvent(UUID eventId) {
		this.eventId = eventId;
		this.processedAt = Instant.now();
	}

	public UUID getEventId() {
		return eventId;
	}

	public Instant getProcessedAt() {
		return processedAt;
	}

}
