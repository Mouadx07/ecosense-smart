package ma.emsi.ecosense.observation.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import ma.emsi.ecosense.observation.entity.Measurement;
import ma.emsi.ecosense.observation.entity.MeasurementId;

public interface MeasurementRepository
		extends JpaRepository<Measurement, MeasurementId>, JpaSpecificationExecutor<Measurement> {

	@Query("select m.variableId from Measurement m where m.sensorId = :sensorId and m.time = :time")
	Set<UUID> findVariableIdsBySensorIdAndTime(UUID sensorId, Instant time);

	@Query("select max(m.time) from Measurement m where m.sensorId = :sensorId")
	Optional<Instant> findLatestTime(UUID sensorId);

	@Query("""
			select m from Measurement m
			where m.sensorId = :sensorId and m.time >= :from and m.time <= :to
			""")
	List<Measurement> findBySensorBetween(UUID sensorId, Instant from, Instant to);

	/**
	 * One row per bucket: bucket start, avg, min, max of the VALID values, and the share of
	 * VALID rows. Buckets without any VALID value are left out.
	 */
	@Query(value = """
			SELECT time_bucket(CAST(:bucket AS interval), time) AS bucket_time,
			       avg(value) FILTER (WHERE quality = 'VALID'),
			       min(value) FILTER (WHERE quality = 'VALID'),
			       max(value) FILTER (WHERE quality = 'VALID'),
			       CAST(count(*) FILTER (WHERE quality = 'VALID') AS double precision) / count(*)
			FROM measurement
			WHERE sensor_id = :sensorId AND variable_id = :variableId AND time >= :from AND time < :to
			GROUP BY bucket_time
			HAVING count(*) FILTER (WHERE quality = 'VALID') > 0
			ORDER BY bucket_time
			""", nativeQuery = true)
	List<Object[]> findTrend(UUID sensorId, UUID variableId, Instant from, Instant to, String bucket);

}
