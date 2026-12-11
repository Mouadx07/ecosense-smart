package ma.emsi.ecosense.prediction.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ModelMetadata(
		String dataset,
		@JsonProperty("model_type") String modelType,
		String version,
		List<String> variables,
		@JsonProperty("window_size") int windowSize,
		List<Integer> horizons,
		List<Double> mean,
		List<Double> std,
		@JsonProperty("trained_at") Instant trainedAt,
		String target,
		@JsonProperty("input_rows_required") int inputRowsRequired,
		@JsonProperty("ffill_limit") Integer ffillLimit,
		@JsonProperty("threshold_p90") double thresholdP90,
		@JsonProperty("tau_regression") double tauRegression,
		@JsonProperty("tau_probability") Double tauProbability,
		@JsonProperty("residual_sigma_1h") double residualSigma1h,
		@JsonProperty("conformal_q") Map<String, Double> conformalQ,
		@JsonProperty("test_metrics") Map<String, Object> testMetrics) {
}
