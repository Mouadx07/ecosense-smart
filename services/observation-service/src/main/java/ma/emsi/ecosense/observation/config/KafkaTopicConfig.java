package ma.emsi.ecosense.observation.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

	@Bean
	NewTopic observationIngestedTopic(@Value("${ecosense.kafka.topics.observation-ingested}") String name) {
		return TopicBuilder.name(name).partitions(3).replicas(1).build();
	}

}
