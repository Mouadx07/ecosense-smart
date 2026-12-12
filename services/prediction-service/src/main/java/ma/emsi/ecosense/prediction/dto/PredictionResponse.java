package ma.emsi.ecosense.prediction.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PredictionResponse(
		UUID id,
		UUID requestId,
		UUID sensorId,
		String modelType,
		String modelVersion,
		Instant windowStart,
		Instant windowEnd,
		double latencyMs,
		Double exceedanceProbability,
		List<PredictedValueDto> values,
		Instant createdAt) {
}
