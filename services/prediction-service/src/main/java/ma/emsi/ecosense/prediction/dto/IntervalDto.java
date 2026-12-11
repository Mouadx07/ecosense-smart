package ma.emsi.ecosense.prediction.dto;

public record IntervalDto(
		int horizon,
		String variable,
		double lower,
		double upper,
		double coverage) {
}
