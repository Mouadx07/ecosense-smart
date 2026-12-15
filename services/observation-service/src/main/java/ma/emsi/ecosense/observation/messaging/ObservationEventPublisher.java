package ma.emsi.ecosense.observation.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import ma.emsi.ecosense.observation.event.ObservationIngestedEvent;

@Component
public class ObservationEventPublisher {

	private final KafkaTemplate<String, Object> kafkaTemplate;
	private final String topic;
	private final Counter ingested;

	public ObservationEventPublisher(KafkaTemplate<String, Object> kafkaTemplate,
			@Value("${ecosense.kafka.topics.observation-ingested}") String topic, MeterRegistry meterRegistry) {
		this.kafkaTemplate = kafkaTemplate;
		this.topic = topic;
		this.ingested = Counter.builder("ecosense.observations.ingested")
				.description("Hourly observation rows committed and published")
				.register(meterRegistry);
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onIngested(ObservationIngestedEvent event) {
		kafkaTemplate.send(topic, event.sensorId().toString(), event);
		ingested.increment();
	}

}
