package ma.emsi.ecosense.observation.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ma.emsi.ecosense.observation.entity.Variable;

public interface VariableRepository extends JpaRepository<Variable, UUID> {

	Optional<Variable> findByCode(String code);

}
