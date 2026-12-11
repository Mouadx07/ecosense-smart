package ma.emsi.ecosense.observation.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.Measurement;
import ma.emsi.ecosense.observation.entity.MeasurementId;

public interface MeasurementRepository extends JpaRepository<Measurement, MeasurementId> {
}
