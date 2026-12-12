package ma.emsi.ecosense.observation.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.Sensor;

public interface SensorRepository extends JpaRepository<Sensor, UUID> {

	Optional<Sensor> findByCode(String code);

	boolean existsByCode(String code);

	boolean existsByCodeAndIdNot(String code, UUID id);

	@EntityGraph(attributePaths = { "variables", "variables.variable" })
	List<Sensor> findAllByOrderByCodeAsc();

	@EntityGraph(attributePaths = { "station", "variables", "variables.variable" })
	Optional<Sensor> findWithVariablesByCode(String code);

}
