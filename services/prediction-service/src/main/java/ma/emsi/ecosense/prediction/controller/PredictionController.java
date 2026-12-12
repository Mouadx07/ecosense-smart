package ma.emsi.ecosense.prediction.controller;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ma.emsi.ecosense.prediction.dto.PredictionCreateRequest;
import ma.emsi.ecosense.prediction.dto.PredictionResponse;
import ma.emsi.ecosense.prediction.service.PredictionService;

@RestController
@RequestMapping("/api/predictions")
public class PredictionController {

	private final PredictionService predictionService;

	public PredictionController(PredictionService predictionService) {
		this.predictionService = predictionService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public PredictionResponse create(@Valid @RequestBody PredictionCreateRequest request, Principal principal) {
		return predictionService.requestPrediction(request, principal == null ? "anonymous" : principal.getName());
	}

}
