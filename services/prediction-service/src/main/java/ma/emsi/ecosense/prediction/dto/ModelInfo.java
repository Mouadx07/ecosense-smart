package ma.emsi.ecosense.prediction.dto;

import java.util.List;
import java.util.Map;

public record ModelInfo(
		String dataset,
		String modelType,
		String version,
		List<String> variables,
		int windowSize,
		List<Integer> horizons,
		String target,
		Map<String, Object> card) {
}
