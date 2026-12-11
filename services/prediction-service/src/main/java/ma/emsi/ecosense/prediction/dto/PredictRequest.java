package ma.emsi.ecosense.prediction.dto;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PredictRequest(
		String dataset,
		@JsonProperty("model_type") String modelType,
		List<List<Double>> rows,
		List<Instant> timestamps) {
}
