package ma.emsi.ecosense.observation.mapper;

import org.mapstruct.Mapper;

import ma.emsi.ecosense.observation.dto.ImportJobResponse;
import ma.emsi.ecosense.observation.entity.ImportJob;

@Mapper
public interface ImportJobMapper {

	ImportJobResponse toResponse(ImportJob job);

}
