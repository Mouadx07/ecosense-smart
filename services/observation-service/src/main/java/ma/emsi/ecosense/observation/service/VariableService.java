package ma.emsi.ecosense.observation.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.emsi.ecosense.observation.dto.VariableDto;
import ma.emsi.ecosense.observation.entity.Variable;
import ma.emsi.ecosense.observation.exception.ResourceConflictException;
import ma.emsi.ecosense.observation.exception.ResourceNotFoundException;
import ma.emsi.ecosense.observation.mapper.VariableMapper;
import ma.emsi.ecosense.observation.repository.VariableRepository;

@Service
@Transactional(readOnly = true)
public class VariableService {

	private final VariableRepository variables;
	private final VariableMapper mapper;

	public VariableService(VariableRepository variables, VariableMapper mapper) {
		this.variables = variables;
		this.mapper = mapper;
	}

	public List<VariableDto> findAll() {
		return mapper.toDtos(variables.findAllByOrderByCodeAsc());
	}

	@Transactional
	public VariableDto update(UUID id, VariableDto dto) {
		Variable variable = variables.findById(id).orElseThrow(() -> new ResourceNotFoundException("Variable", id));
		if (dto.minValid() != null && dto.maxValid() != null && dto.minValid() > dto.maxValid()) {
			throw new IllegalArgumentException("minValid must not be greater than maxValid");
		}
		if (variables.existsByCodeAndIdNot(dto.code(), id)) {
			throw new ResourceConflictException("Variable code already exists: " + dto.code());
		}
		mapper.update(dto, variable);
		return mapper.toDto(variable);
	}

}
