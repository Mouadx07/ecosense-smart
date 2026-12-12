package ma.emsi.ecosense.prediction.messaging;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.prediction.event.ObservationIngestedEvent;
import ma.emsi.ecosense.prediction.service.EvaluationService;

@Component
public class ObservationEventListener {

	private final EvaluationService evaluationService;

	public ObservationEventListener(EvaluationService evaluationService) {
		this.evaluationService = evaluationService;
	}

	@KafkaListener(topics = "${ecosense.kafka.topics.observation-ingested}", groupId = "prediction-service")
	public void onIngested(ObservationIngestedEvent event) {
		evaluationService.evaluate(event);
	}

}
