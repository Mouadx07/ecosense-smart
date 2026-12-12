package ma.emsi.ecosense.prediction.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ma.emsi.ecosense.prediction.dto.PredictedValueDto;

public record PredictionCreatedEvent(
		UUID eventId,
		Instant occurredAt,
		UUID predictionId,
		UUID sensorId,
		String modelType,
		String modelVersion,
		List<PredictedValueDto> values,
		Double exceedanceProbability,
		Double residualSigma1h) {
}
