package ma.emsi.ecosense.prediction.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import ma.emsi.ecosense.prediction.entity.Prediction;

public interface PredictionRepository extends JpaRepository<Prediction, UUID>, JpaSpecificationExecutor<Prediction> {

	Optional<Prediction> findByRequestId(UUID requestId);

}
