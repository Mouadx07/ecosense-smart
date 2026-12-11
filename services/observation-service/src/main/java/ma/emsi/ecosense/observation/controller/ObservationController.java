package ma.emsi.ecosense.observation.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ma.emsi.ecosense.observation.dto.MeasurementBatchRequest;
import ma.emsi.ecosense.observation.dto.MeasurementBatchResponse;
import ma.emsi.ecosense.observation.service.ObservationService;

@RestController
@RequestMapping("/api/observations")
public class ObservationController {

	private final ObservationService observationService;

	public ObservationController(ObservationService observationService) {
		this.observationService = observationService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public MeasurementBatchResponse ingest(@Valid @RequestBody MeasurementBatchRequest batch) {
		return observationService.ingest(batch);
	}

}
