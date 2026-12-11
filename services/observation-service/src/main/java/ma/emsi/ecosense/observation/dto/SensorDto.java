package ma.emsi.ecosense.observation.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.emsi.ecosense.observation.entity.SensorStatus;

/** {@code variableCodes} is ordered: the index of a code is its column position in the model input. */
public record SensorDto(
		UUID id,
		@NotNull UUID stationId,
		@NotBlank @Size(max = 32) String code,
		@NotBlank @Size(max = 100) String name,
		@NotNull SensorStatus status,
		@NotNull List<@NotBlank String> variableCodes) {
}
