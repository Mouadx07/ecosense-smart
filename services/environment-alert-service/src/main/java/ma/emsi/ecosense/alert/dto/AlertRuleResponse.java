package ma.emsi.ecosense.alert.dto;

import java.time.Instant;
import java.util.UUID;

public record AlertRuleResponse(
		String id,
		String name,
		String type,
		UUID sensorId,
		String variableCode,
		String source,
		Double threshold,
		Double sigmaFactor,
		String severity,
		boolean enabled,
		Instant createdAt,
		Double probabilityMin,
		Double driftRatio,
		Integer driftWindowHours) {
}
