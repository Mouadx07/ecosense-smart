package ma.emsi.ecosense.alert.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.ResidualPoint;

public interface ResidualPointRepository extends MongoRepository<ResidualPoint, String> {
}
