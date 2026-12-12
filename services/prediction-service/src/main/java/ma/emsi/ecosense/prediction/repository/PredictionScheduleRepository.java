package ma.emsi.ecosense.prediction.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.prediction.entity.PredictionSchedule;

public interface PredictionScheduleRepository extends JpaRepository<PredictionSchedule, UUID> {

	List<PredictionSchedule> findByActiveTrue();

}
