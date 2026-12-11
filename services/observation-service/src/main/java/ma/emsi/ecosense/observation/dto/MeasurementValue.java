package ma.emsi.ecosense.observation.dto;

import jakarta.validation.constraints.NotBlank;

public record MeasurementValue(@NotBlank String variableCode, Double value) {
}
