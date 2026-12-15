package ma.emsi.ecosense.alert.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ma.emsi.ecosense.alert.dto.AlertRuleRequest;
import ma.emsi.ecosense.alert.dto.AlertRuleResponse;
import ma.emsi.ecosense.alert.service.AlertRuleService;

@RestController
@RequestMapping("/api/alert-rules")
public class AlertRuleController {

	private final AlertRuleService ruleService;

	public AlertRuleController(AlertRuleService ruleService) {
		this.ruleService = ruleService;
	}

	@PreAuthorize("hasRole('ANALYST')")
	@GetMapping
	public List<AlertRuleResponse> list() {
		return ruleService.findAll();
	}

	@PreAuthorize("hasRole('ADMIN')")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public AlertRuleResponse create(@Valid @RequestBody AlertRuleRequest rule, Principal principal) {
		return ruleService.create(rule, principal == null ? "anonymous" : principal.getName());
	}

	@PreAuthorize("hasRole('ADMIN')")
	@PutMapping("/{id}")
	public AlertRuleResponse update(@PathVariable String id, @Valid @RequestBody AlertRuleRequest rule) {
		return ruleService.update(id, rule);
	}

	@PreAuthorize("hasRole('ADMIN')")
	@PatchMapping("/{id}/enabled")
	public AlertRuleResponse toggleEnabled(@PathVariable String id) {
		return ruleService.toggleEnabled(id);
	}

}
