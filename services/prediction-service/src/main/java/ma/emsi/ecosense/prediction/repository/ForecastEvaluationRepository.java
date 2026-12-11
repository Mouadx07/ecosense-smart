package ma.emsi.ecosense.prediction.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.prediction.entity.ForecastEvaluation;

public interface ForecastEvaluationRepository extends JpaRepository<ForecastEvaluation, Long> {
}
