package ma.emsi.ecosense.alert.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import ma.emsi.ecosense.alert.dto.AlertRuleRequest;

@ConfigurationProperties("alert")
public record AlertProperties(List<AlertRuleRequest> defaultRules) {

	public AlertProperties {
		defaultRules = defaultRules == null ? List.of() : List.copyOf(defaultRules);
	}

}
