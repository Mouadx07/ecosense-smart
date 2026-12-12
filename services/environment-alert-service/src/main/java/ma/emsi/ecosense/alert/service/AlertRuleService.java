package ma.emsi.ecosense.alert.service;

import java.util.List;

import org.springframework.stereotype.Service;

import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.dto.AlertRuleRequest;
import ma.emsi.ecosense.alert.dto.AlertRuleResponse;
import ma.emsi.ecosense.alert.exception.ResourceNotFoundException;
import ma.emsi.ecosense.alert.mapper.AlertRuleMapper;
import ma.emsi.ecosense.alert.repository.AlertRuleRepository;

@Service
public class AlertRuleService {

	private final AlertRuleRepository rules;

	private final AlertRuleMapper mapper;

	public AlertRuleService(AlertRuleRepository rules, AlertRuleMapper mapper) {
		this.rules = rules;
		this.mapper = mapper;
	}

	public List<AlertRuleResponse> findAll() {
		return rules.findAll().stream().map(mapper::toResponse).toList();
	}

	public AlertRuleResponse create(AlertRuleRequest request, String createdBy) {
		AlertRule rule = mapper.toDocument(request);
		rule.setCreatedBy(createdBy);
		return mapper.toResponse(rules.save(rule));
	}

	public AlertRuleResponse update(String id, AlertRuleRequest request) {
		AlertRule rule = load(id);
		mapper.update(request, rule);
		return mapper.toResponse(rules.save(rule));
	}

	public AlertRuleResponse toggleEnabled(String id) {
		AlertRule rule = load(id);
		rule.setEnabled(!rule.isEnabled());
		return mapper.toResponse(rules.save(rule));
	}

	private AlertRule load(String id) {
		return rules.findById(id).orElseThrow(() -> new ResourceNotFoundException("Alert rule", id));
	}

}
