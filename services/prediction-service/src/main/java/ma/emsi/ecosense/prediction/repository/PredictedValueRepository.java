package ma.emsi.ecosense.prediction.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.prediction.entity.PredictedValue;

public interface PredictedValueRepository extends JpaRepository<PredictedValue, Long> {
}
