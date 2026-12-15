package ma.emsi.ecosense.observation.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.emsi.ecosense.observation.dto.MeasurementBatchRequest;
import ma.emsi.ecosense.observation.dto.MeasurementBatchResponse;
import ma.emsi.ecosense.observation.dto.MeasurementResponse;
import ma.emsi.ecosense.observation.dto.TrendResponse;
import ma.emsi.ecosense.observation.dto.WindowResponse;
import ma.emsi.ecosense.observation.service.ObservationQueryService;
import ma.emsi.ecosense.observation.service.ObservationService;

@RestController
@RequestMapping("/api/observations")
public class ObservationController {

	private final ObservationService observationService;
	private final ObservationQueryService queryService;

	public ObservationController(ObservationService observationService, ObservationQueryService queryService) {
		this.observationService = observationService;
		this.queryService = queryService;
	}

	@PreAuthorize("hasRole('SENSOR')")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public MeasurementBatchResponse ingest(@Valid @RequestBody MeasurementBatchRequest batch) {
		return observationService.ingest(batch);
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping
	public List<MeasurementResponse> search(
			@RequestParam(required = false) UUID sensorId,
			@RequestParam(required = false) String variable,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "100") @Min(1) @Max(1000) int size) {
		return queryService.search(sensorId, variable, from, to, page, size);
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping("/{id}")
	public MeasurementResponse findById(@PathVariable String id) {
		return queryService.findById(id);
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping("/trends")
	public TrendResponse trends(
			@RequestParam UUID sensorId,
			@RequestParam String variable,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
			@RequestParam(defaultValue = "1h") String bucket) {
		return queryService.trends(sensorId, variable, from, to, bucket);
	}

	@PreAuthorize("hasRole('SERVICE')")
	@GetMapping("/window")
	public WindowResponse window(@RequestParam UUID sensorId, @RequestParam @Min(1) @Max(2000) int size) {
		return queryService.window(sensorId, size);
	}

}
