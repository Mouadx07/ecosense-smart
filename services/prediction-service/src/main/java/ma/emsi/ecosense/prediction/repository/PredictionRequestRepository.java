package ma.emsi.ecosense.prediction.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.prediction.entity.PredictionRequest;

public interface PredictionRequestRepository extends JpaRepository<PredictionRequest, UUID> {
}
