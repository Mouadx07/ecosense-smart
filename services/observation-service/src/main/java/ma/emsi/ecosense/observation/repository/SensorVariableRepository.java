package ma.emsi.ecosense.observation.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.SensorVariable;
import ma.emsi.ecosense.observation.entity.SensorVariableId;

public interface SensorVariableRepository extends JpaRepository<SensorVariable, SensorVariableId> {

	List<SensorVariable> findByIdSensorIdOrderByPositionAsc(UUID sensorId);

}
