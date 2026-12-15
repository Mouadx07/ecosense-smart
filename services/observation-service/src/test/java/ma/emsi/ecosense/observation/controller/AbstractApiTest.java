package ma.emsi.ecosense.observation.controller;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import io.restassured.RestAssured;
import ma.emsi.ecosense.observation.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
abstract class AbstractApiTest {

	static final String JENA_STATION_ID = "10000000-0000-0000-0000-000000000001";

	@ServiceConnection
	static final PostgreSQLContainer TIMESCALE = new PostgreSQLContainer(
			DockerImageName.parse("timescale/timescaledb:2.17.2-pg16").asCompatibleSubstituteFor("postgres"));

	@ServiceConnection
	static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

	static {
		TIMESCALE.start();
		KAFKA.start();
	}

	@LocalServerPort
	int port;

	@BeforeEach
	void configureRestAssured() {
		RestAssured.port = port;
		RestAssured.requestSpecification = TestJwt.as("ADMIN", "SENSOR", "SERVICE");
	}

}
