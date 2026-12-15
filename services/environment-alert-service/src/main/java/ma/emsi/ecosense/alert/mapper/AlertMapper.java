package ma.emsi.ecosense.alert.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.StatusChange;
import ma.emsi.ecosense.alert.dto.AlertResponse;
import ma.emsi.ecosense.alert.dto.StatusChangeDto;

@Mapper
public interface AlertMapper {

	@Mapping(target = "history", source = "statusHistory")
	AlertResponse toResponse(Alert alert);

	StatusChangeDto toDto(StatusChange change);

}
