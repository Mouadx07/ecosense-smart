package ma.emsi.ecosense.prediction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import ma.emsi.ecosense.prediction.client.InferenceClient;
import ma.emsi.ecosense.prediction.client.ObservationClient;

@SpringBootTest(properties = { "spring.cloud.config.enabled=false", "spring.cloud.consul.enabled=false" })
@Testcontainers
class PredictionServiceApplicationTests {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

	@Autowired
	ObservationClient observationClient;

	@Autowired
	InferenceClient inferenceClient;

	@Test
	void contextLoadsWithFeignClients() {
		assertThat(observationClient).isNotNull();
		assertThat(inferenceClient).isNotNull();
	}

}
