package ma.emsi.ecosense.alert.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.ForecastSnapshot;

public interface ForecastSnapshotRepository extends MongoRepository<ForecastSnapshot, String> {

	Optional<ForecastSnapshot> findBySensorIdAndVariableCodeAndTargetTimeAndHorizonHours(UUID sensorId,
			String variableCode, Instant targetTime, int horizonHours);

}
