package ma.emsi.ecosense.observation.dto;

import java.time.Instant;

public record TrendPoint(Instant time, double avg, double min, double max, double validRatio) {
}
