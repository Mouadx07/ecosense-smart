package ma.emsi.ecosense.alert.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.document.RuleType;

public interface AlertRuleRepository extends MongoRepository<AlertRule, String> {

	List<AlertRule> findBySensorIdAndVariableCodeAndEnabledTrue(UUID sensorId, String variableCode);

	List<AlertRule> findByTypeAndVariableCodeAndEnabledTrue(RuleType type, String variableCode);

	List<AlertRule> findByTypeAndEnabledTrue(RuleType type);

}
