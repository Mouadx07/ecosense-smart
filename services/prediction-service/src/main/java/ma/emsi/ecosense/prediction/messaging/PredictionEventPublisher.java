package ma.emsi.ecosense.prediction.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import ma.emsi.ecosense.prediction.event.PredictionCreatedEvent;

@Component
public class PredictionEventPublisher {

	private final KafkaTemplate<String, Object> kafkaTemplate;
	private final String topic;

	public PredictionEventPublisher(KafkaTemplate<String, Object> kafkaTemplate,
			@Value("${ecosense.kafka.topics.prediction-created}") String topic) {
		this.kafkaTemplate = kafkaTemplate;
		this.topic = topic;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onCreated(PredictionCreatedEvent event) {
		kafkaTemplate.send(topic, event.sensorId().toString(), event);
	}

}
