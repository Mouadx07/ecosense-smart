package ma.emsi.ecosense.alert.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.alert.event.PredictionCreatedEvent;
import ma.emsi.ecosense.alert.service.ActivityService;
import ma.emsi.ecosense.alert.service.AlertEvaluationService;

@Component
public class PredictionEventListener {

	private final AlertEvaluationService evaluationService;

	private final ActivityService activityService;

	public PredictionEventListener(AlertEvaluationService evaluationService, ActivityService activityService) {
		this.evaluationService = evaluationService;
		this.activityService = activityService;
	}

	@KafkaListener(topics = "${ecosense.kafka.topics.prediction-created}", groupId = "alert-service",
			properties = "spring.json.value.default.type=ma.emsi.ecosense.alert.event.PredictionCreatedEvent")
	public void onPredictionCreated(PredictionCreatedEvent event) {
		if (evaluationService.evaluateForecast(event)) {
			activityService.recordPrediction(event);
		}
	}

}
