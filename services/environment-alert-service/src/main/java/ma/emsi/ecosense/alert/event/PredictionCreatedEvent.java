package ma.emsi.ecosense.alert.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PredictionCreatedEvent(
		UUID eventId,
		Instant occurredAt,
		UUID predictionId,
		UUID sensorId,
		String modelType,
		String modelVersion,
		List<PredictedValue> values,
		Double exceedanceProbability,
		Double residualSigma1h) {

	public record PredictedValue(int horizonHours, Instant targetTime, String variableCode, double value,
			Double lowerBound, Double upperBound) {
	}

}
