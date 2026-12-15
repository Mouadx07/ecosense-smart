package ma.emsi.ecosense.observation.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ma.emsi.ecosense.observation.dto.SensorDto;
import ma.emsi.ecosense.observation.service.SensorService;

@RestController
@RequestMapping("/api/sensors")
public class SensorController {

	private final SensorService sensorService;

	public SensorController(SensorService sensorService) {
		this.sensorService = sensorService;
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping
	public List<SensorDto> list() {
		return sensorService.findAll();
	}

	@PreAuthorize("hasRole('ADMIN')")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public SensorDto create(@Valid @RequestBody SensorDto sensor) {
		return sensorService.create(sensor);
	}

	@PreAuthorize("hasRole('ADMIN')")
	@PutMapping("/{id}")
	public SensorDto update(@PathVariable UUID id, @Valid @RequestBody SensorDto sensor) {
		return sensorService.update(id, sensor);
	}

}
