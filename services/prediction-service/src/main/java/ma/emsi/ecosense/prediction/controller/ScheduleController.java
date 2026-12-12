package ma.emsi.ecosense.prediction.controller;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ma.emsi.ecosense.prediction.dto.ScheduleDto;
import ma.emsi.ecosense.prediction.service.ScheduleService;

@RestController
@RequestMapping("/api/schedules")
public class ScheduleController {

	private final ScheduleService scheduleService;

	public ScheduleController(ScheduleService scheduleService) {
		this.scheduleService = scheduleService;
	}

	@GetMapping
	public List<ScheduleDto> list() {
		return scheduleService.findAll();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ScheduleDto create(@Valid @RequestBody ScheduleDto schedule, Principal principal) {
		return scheduleService.create(schedule, principal == null ? "anonymous" : principal.getName());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable UUID id) {
		scheduleService.delete(id);
	}

}
