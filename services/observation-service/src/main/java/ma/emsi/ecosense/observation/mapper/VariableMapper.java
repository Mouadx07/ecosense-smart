package ma.emsi.ecosense.observation.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import ma.emsi.ecosense.observation.dto.VariableDto;
import ma.emsi.ecosense.observation.entity.Variable;

@Mapper
public interface VariableMapper {

	VariableDto toDto(Variable variable);

	List<VariableDto> toDtos(List<Variable> variables);

	@Mapping(target = "id", ignore = true)
	void update(VariableDto dto, @MappingTarget Variable variable);

}
