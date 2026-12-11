package ma.emsi.ecosense.observation.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.Station;

public interface StationRepository extends JpaRepository<Station, UUID> {

	Optional<Station> findByCode(String code);

}
