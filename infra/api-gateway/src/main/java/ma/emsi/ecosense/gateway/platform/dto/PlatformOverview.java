package ma.emsi.ecosense.gateway.platform.dto;

import java.time.Instant;
import java.util.List;

public record PlatformOverview(Instant generatedAt, List<ComponentStatus> components,
		List<KafkaTopicFlow> kafkaTopics, Resilience resilience) {
}
