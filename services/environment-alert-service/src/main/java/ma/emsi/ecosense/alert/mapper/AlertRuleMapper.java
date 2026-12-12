package ma.emsi.ecosense.alert.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.dto.AlertRuleRequest;
import ma.emsi.ecosense.alert.dto.AlertRuleResponse;

@Mapper
public interface AlertRuleMapper {

	AlertRuleResponse toResponse(AlertRule rule);

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "createdBy", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	AlertRule toDocument(AlertRuleRequest request);

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "createdBy", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	void update(AlertRuleRequest request, @MappingTarget AlertRule rule);

}
