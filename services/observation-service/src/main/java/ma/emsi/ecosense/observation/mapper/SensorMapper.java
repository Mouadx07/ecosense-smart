package ma.emsi.ecosense.observation.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ma.emsi.ecosense.observation.dto.SensorDto;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.entity.SensorVariable;

@Mapper
public interface SensorMapper {

	@Mapping(target = "stationId", source = "station.id")
	@Mapping(target = "variableCodes", source = "variables")
	SensorDto toDto(Sensor sensor);

	List<SensorDto> toDtos(List<Sensor> sensors);

	default String variableCode(SensorVariable sensorVariable) {
		return sensorVariable.getVariable().getCode();
	}

}
