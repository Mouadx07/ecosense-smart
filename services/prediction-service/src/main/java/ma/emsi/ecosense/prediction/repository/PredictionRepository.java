package ma.emsi.ecosense.prediction.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.prediction.entity.Prediction;

public interface PredictionRepository extends JpaRepository<Prediction, UUID> {

	Optional<Prediction> findByRequestId(UUID requestId);

}
