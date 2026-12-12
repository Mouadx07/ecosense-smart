package ma.emsi.ecosense.observation.service.csv;

import java.time.Instant;
import java.util.List;

import ma.emsi.ecosense.observation.dto.MeasurementValue;

public record ParsedRow(Instant timestamp, List<MeasurementValue> values) {
}
