package ma.emsi.ecosense.alert.repository;

import java.util.UUID;

import org.springframework.data.mongodb.repository.MongoRepository;

import ma.emsi.ecosense.alert.document.ProcessedEvent;

public interface ProcessedEventRepository extends MongoRepository<ProcessedEvent, UUID> {
}
