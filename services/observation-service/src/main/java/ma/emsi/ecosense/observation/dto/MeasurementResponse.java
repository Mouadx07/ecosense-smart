package ma.emsi.ecosense.observation.dto;

import java.time.Instant;
import java.util.UUID;

import ma.emsi.ecosense.observation.entity.MeasurementSource;
import ma.emsi.ecosense.observation.entity.QualityFlag;

public record MeasurementResponse(
		UUID sensorId,
		String variableCode,
		Instant time,
		Double value,
		QualityFlag quality,
		MeasurementSource source) {
}
