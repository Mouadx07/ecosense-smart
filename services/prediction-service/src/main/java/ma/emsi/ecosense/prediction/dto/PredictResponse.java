package ma.emsi.ecosense.prediction.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PredictResponse(
		String dataset,
		@JsonProperty("model_type") String modelType,
		@JsonProperty("model_version") String modelVersion,
		List<Integer> horizons,
		List<String> variables,
		List<List<Double>> values,
		List<IntervalDto> intervals,
		@JsonProperty("exceedance_probability") Double exceedanceProbability,
		@JsonProperty("latency_ms") double latencyMs) {
}
