package ma.emsi.ecosense.alert.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.AlertRule;

public interface AlertRuleRepository extends MongoRepository<AlertRule, String> {

	List<AlertRule> findBySensorIdAndVariableCodeAndEnabledTrue(UUID sensorId, String variableCode);

}
