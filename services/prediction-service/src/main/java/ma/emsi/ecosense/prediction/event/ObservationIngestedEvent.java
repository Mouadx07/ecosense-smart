package ma.emsi.ecosense.prediction.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationIngestedEvent(
		UUID eventId,
		Instant occurredAt,
		UUID sensorId,
		String stationCode,
		Instant timestamp,
		List<MeasurementValue> values) {

	public record MeasurementValue(String variableCode, Double value, String quality) {
	}

}
