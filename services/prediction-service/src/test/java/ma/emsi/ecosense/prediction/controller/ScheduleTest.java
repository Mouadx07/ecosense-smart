package ma.emsi.ecosense.prediction.controller;

import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.github.tomakehurst.wiremock.WireMockServer;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import ma.emsi.ecosense.prediction.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
class ScheduleTest {

	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

	@ServiceConnection
	static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

	static final String SERVICE_TOKEN_RESPONSE = """
			{"access_token": "service-token", "token_type": "Bearer", "expires_in": 300}""";

	static final WireMockServer WIREMOCK = new WireMockServer(options().dynamicPort());

	static {
		POSTGRES.start();
		KAFKA.start();
		WIREMOCK.start();
	}

	@DynamicPropertySource
	static void services(DynamicPropertyRegistry registry) {
		registry.add("spring.cloud.discovery.client.simple.instances.observation-service[0].uri", WIREMOCK::baseUrl);
		registry.add("spring.security.oauth2.client.provider.keycloak.token-uri", () -> WIREMOCK.baseUrl() + "/token");
		registry.add("spring.cloud.discovery.client.simple.instances.ai-inference[0].uri", WIREMOCK::baseUrl);
	}

	@LocalServerPort
	int port;

	@Autowired
	JdbcTemplate jdbc;

	@AfterAll
	static void stopWireMock() {
		WIREMOCK.stop();
	}

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		RestAssured.requestSpecification = TestJwt.as("ADMIN");
		WIREMOCK.stubFor(post(urlPathEqualTo("/token")).willReturn(okJson(SERVICE_TOKEN_RESPONSE)));
	}

	@Test
	void activeScheduleCreatesScheduledRequests() throws InterruptedException {
		UUID sensorId = UUID.randomUUID();
		stubSensor(sensorId);

		String id = given()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", sensorId, "modelType", "GRU", "cronExpression", "*/2 * * * * *",
						"active", true))
		.when()
				.post("/api/schedules")
		.then()
				.statusCode(201)
				.body("id", notNullValue())
				.body("modelType", equalTo("GRU"))
				.body("active", equalTo(true))
				.extract().path("id");

		given().when().get("/api/schedules").then().statusCode(200).body("id", hasItem(id));

		String countSql = """
				select count(*) from prediction_request r join prediction p on p.request_id = r.id
				where r.trigger_type = 'SCHEDULED' and r.schedule_id = ?::uuid and r.status = 'COMPLETED'""";
		long deadline = System.currentTimeMillis() + 15_000;
		long completed = 0;
		while (completed < 2 && System.currentTimeMillis() < deadline) {
			Thread.sleep(250);
			completed = jdbc.queryForObject(countSql, Long.class, id);
		}
		assertThat(completed).isGreaterThanOrEqualTo(2);

		given().when().delete("/api/schedules/{id}", id).then().statusCode(204);
		long afterDelete = jdbc.queryForObject(
				"select count(*) from prediction_request where trigger_type = 'SCHEDULED' and sensor_id = ?",
				Long.class, sensorId);
		Thread.sleep(3_000);
		assertThat(jdbc.queryForObject(
				"select count(*) from prediction_request where trigger_type = 'SCHEDULED' and sensor_id = ?",
				Long.class, sensorId)).isEqualTo(afterDelete);
	}

	@Test
	void inactiveScheduleDoesNotRun() throws InterruptedException {
		UUID sensorId = UUID.randomUUID();
		stubSensor(sensorId);

		String id = given()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", sensorId, "modelType", "GRU", "cronExpression", "* * * * * *",
						"active", false))
		.when()
				.post("/api/schedules")
		.then()
				.statusCode(201)
				.extract().path("id");

		Thread.sleep(2_500);
		assertThat(jdbc.queryForObject("select count(*) from prediction_request where sensor_id = ?", Long.class,
				sensorId)).isZero();
		given().when().delete("/api/schedules/{id}", id).then().statusCode(204);
	}

	@Test
	void rejectsInvalidCron() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", UUID.randomUUID(), "modelType", "GRU", "cronExpression", "every hour",
						"active", true))
		.when()
				.post("/api/schedules")
		.then()
				.statusCode(400)
				.body("status", equalTo(400))
				.body("path", equalTo("/api/schedules"));
	}

	@Test
	void rejectsMissingFields() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("modelType", "GRU"))
		.when()
				.post("/api/schedules")
		.then()
				.statusCode(400);
	}

	@Test
	void deleteUnknownScheduleReturns404() {
		given().when().delete("/api/schedules/{id}", UUID.randomUUID()).then()
				.statusCode(404)
				.body("status", equalTo(404));
	}

	private static void stubSensor(UUID sensorId) {
		WIREMOCK.stubFor(get(urlPathEqualTo("/models/uci_air_quality/gru")).willReturn(okJson(METADATA)));
		WIREMOCK.stubFor(post(urlPathEqualTo("/predict")).willReturn(okJson(PREDICTION)));
		WIREMOCK.stubFor(get(urlPathEqualTo("/api/observations/window"))
				.withQueryParam("sensorId", matching(sensorId.toString()))
				.withQueryParam("size", matching("1"))
				.willReturn(okJson(WINDOW_PROBE.formatted(sensorId))));
		WIREMOCK.stubFor(get(urlPathEqualTo("/api/observations/window"))
				.withQueryParam("sensorId", matching(sensorId.toString()))
				.withQueryParam("size", matching("2"))
				.willReturn(okJson(WINDOW.formatted(sensorId))));
	}

	private static final String WINDOW_PROBE = """
			{"sensorId":"%s","dataset":"UCI_AIR_QUALITY","variables":["PT08.S1","CO","T"],
			 "timestamps":["2005-02-18T12:00:00Z"],"values":[[1.0,1.0,1.0]],"complete":false,"missingRatio":0.0}""";

	private static final String WINDOW = """
			{"sensorId":"%s","dataset":"UCI_AIR_QUALITY","variables":["PT08.S1","CO","T"],
			 "timestamps":["2005-02-18T11:00:00Z","2005-02-18T12:00:00Z"],
			 "values":[[1070.0,2.2,15.0],[1080.0,2.3,15.5]],"complete":true,"missingRatio":0.0}""";

	private static final String METADATA = """
			{"dataset":"uci_air_quality","model_type":"gru","version":"uci-gru-3.1.1",
			 "variables":["PT08.S1(CO)","CO(GT)","T"],"window_size":1,"horizons":[1,6,24],
			 "mean":[1000.0,2.0,15.0],"std":[100.0,1.0,5.0],"trained_at":"2026-11-01T00:00:00Z",
			 "target":"CO(GT)","input_rows_required":2,"ffill_limit":3,"threshold_p90":4.10,
			 "tau_regression":3.5,"tau_probability":0.4,"residual_sigma_1h":0.42,
			 "conformal_q":{"1":0.5,"6":0.8,"24":1.1},"test_metrics":{}}""";

	private static final String PREDICTION = """
			{"dataset":"uci_air_quality","model_type":"gru","model_version":"uci-gru-3.1.1",
			 "horizons":[1,6,24],"variables":["PT08.S1(CO)","CO(GT)","T"],
			 "values":[[1090.0,2.1,15.8],[1100.0,2.6,16.4],[1110.0,3.0,17.0]],
			 "intervals":[{"horizon":1,"variable":"CO(GT)","lower":1.6,"upper":2.6,"coverage":0.9}],
			 "exceedance_probability":0.12,"latency_ms":20.0}""";

}
