package ma.emsi.ecosense.gateway.platform.dto;

import java.util.List;

public record KafkaTopicFlow(String topic, Double messagesPerMinute, Long lag, Long deadLetters,
		List<String> consumers) {
}
