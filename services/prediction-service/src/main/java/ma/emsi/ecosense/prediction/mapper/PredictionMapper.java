package ma.emsi.ecosense.prediction.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ma.emsi.ecosense.prediction.dto.PredictedValueDto;
import ma.emsi.ecosense.prediction.dto.PredictionResponse;
import ma.emsi.ecosense.prediction.entity.PredictedValue;
import ma.emsi.ecosense.prediction.entity.Prediction;

@Mapper
public interface PredictionMapper {

	@Mapping(target = "requestId", source = "request.id")
	@Mapping(target = "sensorId", source = "request.sensorId")
	@Mapping(target = "modelType", source = "request.modelType")
	PredictionResponse toResponse(Prediction prediction);

	PredictedValueDto toDto(PredictedValue value);

}
