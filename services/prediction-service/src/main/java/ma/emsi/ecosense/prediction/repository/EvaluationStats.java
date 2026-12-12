package ma.emsi.ecosense.prediction.repository;

import ma.emsi.ecosense.prediction.entity.ModelType;

public record EvaluationStats(
		ModelType modelType,
		Integer horizonHours,
		String variableCode,
		Long count,
		Double meanAbsoluteError,
		Double meanSquaredError,
		Long bounded,
		Long insideInterval) {
}
