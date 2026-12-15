package ma.emsi.ecosense.alert.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AlertResponse(
		String id,
		String ruleId,
		UUID sensorId,
		String variableCode,
		String type,
		String severity,
		String source,
		Instant eventTime,
		Double observedValue,
		Double predictedValue,
		Double thresholdValue,
		Double residual,
		Double probability,
		Double driftRatio,
		String modelType,
		String status,
		Instant raisedAt,
		List<StatusChangeDto> history) {
}
