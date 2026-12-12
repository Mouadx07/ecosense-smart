package ma.emsi.ecosense.observation.dto;

import java.util.List;
import java.util.UUID;

public record TrendResponse(UUID sensorId, String variableCode, String bucket, List<TrendPoint> points) {
}
