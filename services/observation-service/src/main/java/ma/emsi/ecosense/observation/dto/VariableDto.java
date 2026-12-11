package ma.emsi.ecosense.observation.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VariableDto(
		UUID id,
		@NotBlank @Size(max = 16) String code,
		@NotBlank @Size(max = 100) String label,
		@NotBlank @Size(max = 16) String unit,
		Double minValid,
		Double maxValid,
		Double missingCode) {
}
