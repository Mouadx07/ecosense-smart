package ma.emsi.ecosense.prediction.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ma.emsi.ecosense.prediction.dto.ScheduleDto;
import ma.emsi.ecosense.prediction.entity.PredictionSchedule;

@Mapper
public interface ScheduleMapper {

	ScheduleDto toDto(PredictionSchedule schedule);

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "createdBy", ignore = true)
	PredictionSchedule toEntity(ScheduleDto dto);

}
