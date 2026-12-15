package ma.emsi.ecosense.alert.dto;

import jakarta.validation.constraints.Size;

public record AcknowledgeRequest(@Size(max = 500) String comment) {
}
