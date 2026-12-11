package ma.emsi.ecosense.observation.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record MeasurementBatchRequest(
		@NotBlank String sensorCode,
		@NotNull Instant timestamp,
		@NotEmpty List<@NotNull @Valid MeasurementValue> values) {
}
