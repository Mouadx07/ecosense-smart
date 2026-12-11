package ma.emsi.ecosense.observation.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.Sensor;

public interface SensorRepository extends JpaRepository<Sensor, UUID> {

	Optional<Sensor> findByCode(String code);

}
