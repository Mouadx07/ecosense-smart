package ma.emsi.ecosense.alert.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.service.ActivityService;
import ma.emsi.ecosense.alert.service.AlertEvaluationService;

@Component
public class ObservationEventListener {

	private final AlertEvaluationService evaluationService;

	private final ActivityService activityService;

	public ObservationEventListener(AlertEvaluationService evaluationService, ActivityService activityService) {
		this.evaluationService = evaluationService;
		this.activityService = activityService;
	}

	@KafkaListener(topics = "${ecosense.kafka.topics.observation-ingested}", groupId = "alert-service",
			properties = "spring.json.value.default.type=ma.emsi.ecosense.alert.event.ObservationIngestedEvent")
	public void onObservationIngested(ObservationIngestedEvent event) {
		if (evaluationService.evaluate(event)) {
			activityService.recordObservation(event);
		}
	}

}
