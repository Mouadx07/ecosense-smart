package ma.emsi.ecosense.observation.repository;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import ma.emsi.ecosense.observation.entity.Measurement;
import ma.emsi.ecosense.observation.entity.MeasurementId;

public interface MeasurementRepository extends JpaRepository<Measurement, MeasurementId> {

	@Query("select m.variableId from Measurement m where m.sensorId = :sensorId and m.time = :time")
	Set<UUID> findVariableIdsBySensorIdAndTime(UUID sensorId, Instant time);

}
