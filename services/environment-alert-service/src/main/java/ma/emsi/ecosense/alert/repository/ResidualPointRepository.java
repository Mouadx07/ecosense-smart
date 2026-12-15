package ma.emsi.ecosense.alert.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.ResidualPoint;

public interface ResidualPointRepository extends MongoRepository<ResidualPoint, String> {

	List<ResidualPoint> findByVariableCodeAndTimeAfter(String variableCode, Instant from);

}
