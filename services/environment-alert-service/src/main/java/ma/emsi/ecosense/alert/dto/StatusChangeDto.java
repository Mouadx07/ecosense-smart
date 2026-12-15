package ma.emsi.ecosense.alert.dto;

import java.time.Instant;

public record StatusChangeDto(String status, String changedBy, Instant changedAt, String comment) {
}
