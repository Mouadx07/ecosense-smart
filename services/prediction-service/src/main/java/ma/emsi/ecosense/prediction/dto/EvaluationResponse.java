package ma.emsi.ecosense.prediction.dto;

public record EvaluationResponse(
		String modelType,
		int horizonHours,
		String variableCode,
		long count,
		double mae,
		double rmse,
		Double intervalCoverage) {
}
