package ma.emsi.ecosense.prediction.dto;

import java.time.Instant;

public record PredictedValueDto(
		int horizonHours,
		Instant targetTime,
		String variableCode,
		double value,
		Double lowerBound,
		Double upperBound) {
}
