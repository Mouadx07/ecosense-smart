package ma.emsi.ecosense.alert.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.alert.event.PredictionCreatedEvent;
import ma.emsi.ecosense.alert.service.AlertEvaluationService;

@Component
public class PredictionEventListener {

	private final AlertEvaluationService evaluationService;

	public PredictionEventListener(AlertEvaluationService evaluationService) {
		this.evaluationService = evaluationService;
	}

	@KafkaListener(topics = "${ecosense.kafka.topics.prediction-created}", groupId = "alert-service",
			properties = "spring.json.value.default.type=ma.emsi.ecosense.alert.event.PredictionCreatedEvent")
	public void onPredictionCreated(PredictionCreatedEvent event) {
		evaluationService.evaluateForecast(event);
	}

}
