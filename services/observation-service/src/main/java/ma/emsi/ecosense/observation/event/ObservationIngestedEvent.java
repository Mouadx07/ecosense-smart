package ma.emsi.ecosense.observation.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationIngestedEvent(UUID eventId, Instant occurredAt, UUID sensorId, String stationCode,
		Instant timestamp, List<MeasurementValueEvent> values) {
}
