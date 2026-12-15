package ma.emsi.ecosense.alert.dto;

import java.time.Instant;
import java.util.UUID;

import ma.emsi.ecosense.alert.document.AlertStatus;

public record AlertSearchCriteria(AlertStatus status, UUID sensorId, Instant from, Instant to) {
}
