package ma.emsi.ecosense.prediction.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ma.emsi.ecosense.prediction.entity.PredictionRequest;

public interface PredictionRequestRepository extends JpaRepository<PredictionRequest, UUID> {

	@Modifying
	@Query("update PredictionRequest r set r.schedule = null where r.schedule.id = :scheduleId")
	int detachSchedule(UUID scheduleId);

}
