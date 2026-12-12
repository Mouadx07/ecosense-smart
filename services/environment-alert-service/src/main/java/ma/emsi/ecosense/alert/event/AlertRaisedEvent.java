package ma.emsi.ecosense.alert.event;

import java.time.Instant;
import java.util.UUID;

import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;

public record AlertRaisedEvent(
		UUID eventId,
		Instant occurredAt,
		String alertId,
		UUID sensorId,
		String variableCode,
		RuleType type,
		Severity severity,
		EventSource source,
		double value,
		Double thresholdValue,
		Double residual) {
}
