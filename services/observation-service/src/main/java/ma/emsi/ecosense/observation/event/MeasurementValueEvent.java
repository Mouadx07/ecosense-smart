package ma.emsi.ecosense.observation.event;

import ma.emsi.ecosense.observation.entity.QualityFlag;

public record MeasurementValueEvent(String variableCode, Double value, QualityFlag quality) {
}
