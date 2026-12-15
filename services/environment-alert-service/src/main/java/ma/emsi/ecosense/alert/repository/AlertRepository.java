package ma.emsi.ecosense.alert.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.RuleType;

public interface AlertRepository extends MongoRepository<Alert, String>, AlertSearchRepository {

	Page<Alert> findByStatusOrderByRaisedAtDesc(AlertStatus status, Pageable pageable);

	Page<Alert> findBySensorIdOrderByEventTimeDesc(UUID sensorId, Pageable pageable);

	boolean existsBySensorIdAndVariableCodeAndTypeAndSourceAndEventTimeAndStatus(UUID sensorId, String variableCode,
			RuleType type, EventSource source, Instant eventTime, AlertStatus status);

	List<Alert> findBySensorIdAndVariableCodeAndTypeAndStatusIn(UUID sensorId, String variableCode, RuleType type,
			Collection<AlertStatus> statuses);

	List<Alert> findBySensorIdAndVariableCodeAndTypeAndModelTypeAndStatusIn(UUID sensorId, String variableCode,
			RuleType type, String modelType, Collection<AlertStatus> statuses);

}
