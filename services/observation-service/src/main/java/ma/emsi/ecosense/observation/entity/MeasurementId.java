package ma.emsi.ecosense.observation.entity;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

public record MeasurementId(Instant time, UUID sensorId, UUID variableId) implements Serializable {
}
