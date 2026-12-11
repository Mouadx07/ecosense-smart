package ma.emsi.ecosense.alert.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertStatus;

public interface AlertRepository extends MongoRepository<Alert, String> {

	Page<Alert> findByStatusOrderByRaisedAtDesc(AlertStatus status, Pageable pageable);

	Page<Alert> findBySensorIdOrderByEventTimeDesc(UUID sensorId, Pageable pageable);

}
