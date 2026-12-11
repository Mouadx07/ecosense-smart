package ma.emsi.ecosense.observation.mapper;

import org.mapstruct.Mapper;

import ma.emsi.ecosense.observation.dto.MeasurementResponse;
import ma.emsi.ecosense.observation.entity.Measurement;

@Mapper
public interface MeasurementMapper {

	MeasurementResponse toResponse(Measurement measurement, String variableCode);

}
