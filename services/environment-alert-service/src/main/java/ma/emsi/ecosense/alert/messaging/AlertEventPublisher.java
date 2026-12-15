package ma.emsi.ecosense.alert.messaging;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.event.AlertRaisedEvent;
import ma.emsi.ecosense.alert.service.ActivityService;

@Component
public class AlertEventPublisher {

	private static final Logger log = LoggerFactory.getLogger(AlertEventPublisher.class);

	private final KafkaTemplate<String, Object> kafkaTemplate;

	private final String topic;

	private final ActivityService activityService;

	public AlertEventPublisher(KafkaTemplate<String, Object> kafkaTemplate,
			@Value("${ecosense.kafka.topics.alert-raised}") String topic, ActivityService activityService) {
		this.kafkaTemplate = kafkaTemplate;
		this.topic = topic;
		this.activityService = activityService;
	}

	public void publish(Alert alert, double value) {
		AlertRaisedEvent event = new AlertRaisedEvent(UUID.randomUUID(), Instant.now(), alert.getId(),
				alert.getSensorId(), alert.getVariableCode(), alert.getType(), alert.getSeverity(), alert.getSource(),
				value, alert.getThresholdValue(), alert.getResidual());
		kafkaTemplate.send(topic, alert.getSensorId().toString(), event)
				.whenComplete((result, ex) -> {
					if (ex != null) {
						log.error("Failed to publish alert.raised for alert {}", alert.getId(), ex);
					}
				});
		activityService.recordAlert(event);
	}

}
