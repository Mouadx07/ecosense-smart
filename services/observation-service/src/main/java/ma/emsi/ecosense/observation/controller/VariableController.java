package ma.emsi.ecosense.observation.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ma.emsi.ecosense.observation.dto.VariableDto;
import ma.emsi.ecosense.observation.service.VariableService;

@RestController
@RequestMapping("/api/variables")
public class VariableController {

	private final VariableService variableService;

	public VariableController(VariableService variableService) {
		this.variableService = variableService;
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping
	public List<VariableDto> list() {
		return variableService.findAll();
	}

	@PreAuthorize("hasRole('ADMIN')")
	@PutMapping("/{id}")
	public VariableDto update(@PathVariable UUID id, @Valid @RequestBody VariableDto variable) {
		return variableService.update(id, variable);
	}

}
