package ma.emsi.ecosense.prediction.controller;

import java.security.Principal;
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
import ma.emsi.ecosense.prediction.dto.EvaluationResponse;
import ma.emsi.ecosense.prediction.dto.PredictionCreateRequest;
import ma.emsi.ecosense.prediction.dto.PredictionResponse;
import ma.emsi.ecosense.prediction.entity.ModelType;
import ma.emsi.ecosense.prediction.service.EvaluationService;
import ma.emsi.ecosense.prediction.service.PredictionQueryService;
import ma.emsi.ecosense.prediction.service.PredictionService;

@RestController
@RequestMapping("/api/predictions")
public class PredictionController {

	private final PredictionService predictionService;
	private final PredictionQueryService queryService;
	private final EvaluationService evaluationService;

	public PredictionController(PredictionService predictionService, PredictionQueryService queryService,
			EvaluationService evaluationService) {
		this.predictionService = predictionService;
		this.queryService = queryService;
		this.evaluationService = evaluationService;
	}

	@PreAuthorize("hasRole('ANALYST')")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public PredictionResponse create(@Valid @RequestBody PredictionCreateRequest request, Principal principal) {
		return predictionService.requestPrediction(request, principal == null ? "anonymous" : principal.getName());
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping
	public List<PredictionResponse> search(
			@RequestParam(required = false) UUID sensorId,
			@RequestParam(required = false) ModelType model,
			@RequestParam(required = false) Integer horizon,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return queryService.search(sensorId, model, horizon, from, to, page, size);
	}

	@PreAuthorize("hasRole('ANALYST')")
	@GetMapping("/evaluation")
	public List<EvaluationResponse> evaluation() {
		return evaluationService.summary();
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping("/{id}")
	public PredictionResponse get(@PathVariable String id) {
		return queryService.get(id);
	}

}
