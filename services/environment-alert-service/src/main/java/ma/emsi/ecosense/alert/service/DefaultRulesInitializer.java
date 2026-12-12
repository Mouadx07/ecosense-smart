package ma.emsi.ecosense.alert.service;

import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import ma.emsi.ecosense.alert.config.AlertProperties;
import ma.emsi.ecosense.alert.dto.AlertRuleRequest;
import ma.emsi.ecosense.alert.repository.AlertRuleRepository;

@Component
public class DefaultRulesInitializer implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DefaultRulesInitializer.class);

	private final AlertProperties properties;

	private final AlertRuleRepository rules;

	private final AlertRuleService ruleService;

	private final Validator validator;

	public DefaultRulesInitializer(AlertProperties properties, AlertRuleRepository rules,
			AlertRuleService ruleService, Validator validator) {
		this.properties = properties;
		this.rules = rules;
		this.ruleService = ruleService;
		this.validator = validator;
	}

	@Override
	public void run(ApplicationArguments args) {
		List<AlertRuleRequest> defaults = properties.defaultRules();
		if (defaults.isEmpty() || rules.count() > 0) {
			return;
		}
		defaults.forEach(this::validate);
		defaults.forEach(rule -> ruleService.create(rule, "system"));
		log.info("Seeded {} default alert rules", defaults.size());
	}

	private void validate(AlertRuleRequest rule) {
		Set<ConstraintViolation<AlertRuleRequest>> violations = validator.validate(rule);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException("Invalid default rule " + rule.name(), violations);
		}
	}

}
