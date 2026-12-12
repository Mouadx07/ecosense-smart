package ma.emsi.ecosense.prediction.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.emsi.ecosense.prediction.entity.ModelType;

public record ScheduleDto(
		UUID id,
		@NotNull UUID sensorId,
		@NotNull ModelType modelType,
		@NotBlank @Size(max = 64) String cronExpression,
		@NotNull Boolean active) {
}
