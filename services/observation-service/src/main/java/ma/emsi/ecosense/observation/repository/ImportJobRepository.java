package ma.emsi.ecosense.observation.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.ImportJob;

public interface ImportJobRepository extends JpaRepository<ImportJob, UUID> {
}
