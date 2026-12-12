package ma.emsi.ecosense.prediction.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import ma.emsi.ecosense.prediction.entity.ModelType;

public record PredictionCreateRequest(
		@NotNull UUID sensorId,
		@NotNull ModelType modelType,
		List<@NotNull Integer> horizons) {
}
