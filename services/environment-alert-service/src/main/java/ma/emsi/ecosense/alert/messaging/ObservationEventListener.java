package ma.emsi.ecosense.alert.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.service.AlertEvaluationService;

@Component
public class ObservationEventListener {

	private final AlertEvaluationService evaluationService;

	public ObservationEventListener(AlertEvaluationService evaluationService) {
		this.evaluationService = evaluationService;
	}

	@KafkaListener(topics = "${ecosense.kafka.topics.observation-ingested}", groupId = "alert-service",
			properties = "spring.json.value.default.type=ma.emsi.ecosense.alert.event.ObservationIngestedEvent")
	public void onObservationIngested(ObservationIngestedEvent event) {
		evaluationService.evaluate(event);
	}

}
