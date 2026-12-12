package ma.emsi.ecosense.prediction.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WindowResponse(
		UUID sensorId,
		String dataset,
		List<String> variables,
		List<Instant> timestamps,
		List<List<Double>> values,
		boolean complete,
		double missingRatio) {
}
