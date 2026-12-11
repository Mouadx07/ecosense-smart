package ma.emsi.ecosense.observation.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MeasurementBatchResponse(
		UUID sensorId,
		Instant timestamp,
		int accepted,
		int flagged,
		List<MeasurementResponse> measurements) {
}
