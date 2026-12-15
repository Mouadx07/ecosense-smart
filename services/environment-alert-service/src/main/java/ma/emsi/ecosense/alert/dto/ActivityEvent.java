package ma.emsi.ecosense.alert.dto;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ActivityEvent(
		Type type,
		UUID eventId,
		String topic,
		Instant occurredAt,
		UUID sensorId,
		String stationCode,
		Integer valueCount,
		UUID predictionId,
		String modelType,
		String modelVersion,
		Double exceedanceProbability,
		String alertId,
		RuleType alertType,
		Severity severity,
		String variableCode,
		Double value,
		Double thresholdValue,
		String traceId) {

	public enum Type {
		OBSERVATION, PREDICTION, ALERT
	}

}
