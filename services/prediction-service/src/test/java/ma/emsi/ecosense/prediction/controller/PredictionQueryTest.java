package ma.emsi.ecosense.prediction.controller;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.github.tomakehurst.wiremock.WireMockServer;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;
import ma.emsi.ecosense.prediction.event.ObservationIngestedEvent;
import ma.emsi.ecosense.prediction.event.ObservationIngestedEvent.MeasurementValue;
import ma.emsi.ecosense.prediction.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false",
		"resilience4j.retry.instances.ai-inference.wait-duration=10ms" })
class PredictionQueryTest {

	private static final String TOPIC = "observation.ingested";
	private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

	@ServiceConnection
	static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

	static final WireMockServer WIREMOCK = new WireMockServer(options().dynamicPort());

	static {
		POSTGRES.start();
		KAFKA.start();
		WIREMOCK.start();
	}

	@DynamicPropertySource
	static void services(DynamicPropertyRegistry registry) {
		registry.add("spring.cloud.discovery.client.simple.instances.ai-inference[0].uri", WIREMOCK::baseUrl);
	}

	@LocalServerPort
	int port;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	KafkaTemplate<String, Object> kafka;

	@Autowired
	CircuitBreakerRegistry circuitBreakers;

	@BeforeAll
	static void createTopic() throws Exception {
		try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
			admin.createTopics(List.of(new NewTopic(TOPIC, 1, (short) 1))).all().get();
		}
	}

	@AfterAll
	static void stopWireMock() {
		WIREMOCK.stop();
	}

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		RestAssured.requestSpecification = TestJwt.as("ADMIN");
		WIREMOCK.resetAll();
		circuitBreakers.circuitBreaker("ai-inference").reset();
		jdbc.execute("TRUNCATE forecast_evaluation, predicted_value, prediction, prediction_request, processed_event");
	}

	@Test
	void getsPredictionById() {
		UUID sensorId = UUID.randomUUID();
		UUID predictionId = insertPrediction(sensorId, "GRU", T0);
		insertValue(predictionId, 6, T0.plus(6, ChronoUnit.HOURS), "CO", 2.6, 1.8, 3.4);
		insertValue(predictionId, 6, T0.plus(6, ChronoUnit.HOURS), "T", 16.4, null, null);

		given().when().get("/api/predictions/{id}", predictionId)
		.then()
				.statusCode(200)
				.body("id", equalTo(predictionId.toString()))
				.body("sensorId", equalTo(sensorId.toString()))
				.body("modelType", equalTo("GRU"))
				.body("values", hasSize(2))
				.body("values.find { it.variableCode == 'CO' }.upperBound", equalTo(3.4f))
				.body("values.find { it.variableCode == 'T' }.lowerBound", nullValue());
	}

	@Test
	void returns404ForUnknownPrediction() {
		given().when().get("/api/predictions/{id}", UUID.randomUUID())
				.then().statusCode(404).body("status", equalTo(404));
		given().when().get("/api/predictions/not-a-uuid")
				.then().statusCode(404).body("path", equalTo("/api/predictions/not-a-uuid"));
	}

	@Test
	void searchesBySensorModelHorizonAndPeriod() {
		UUID sensorA = UUID.randomUUID();
		UUID sensorB = UUID.randomUUID();
		UUID older = insertPrediction(sensorA, "GRU", T0);
		insertValue(older, 1, T0.plus(1, ChronoUnit.HOURS), "CO", 2.0, null, null);
		UUID newer = insertPrediction(sensorA, "TRANSFORMER_MT", T0.plus(1, ChronoUnit.DAYS));
		insertValue(newer, 24, T0.plus(2, ChronoUnit.DAYS), "T", 18.0, null, null);
		insertValue(insertPrediction(sensorB, "GRU", T0), 1, T0, "CO", 1.0, null, null);

		given().queryParam("sensorId", sensorA).when().get("/api/predictions")
				.then().statusCode(200).body("id", contains(newer.toString(), older.toString()));
		given().queryParam("sensorId", sensorA).queryParam("model", "GRU").when().get("/api/predictions")
				.then().body("id", contains(older.toString()));
		given().queryParam("sensorId", sensorA).queryParam("horizon", 24).when().get("/api/predictions")
				.then().body("id", contains(newer.toString()));
		given().queryParam("from", T0.plus(12, ChronoUnit.HOURS).toString()).when().get("/api/predictions")
				.then().body("id", contains(newer.toString()));
		given().queryParam("to", T0.plus(12, ChronoUnit.HOURS).toString()).when().get("/api/predictions")
				.then().body("id", hasSize(2));
		given().queryParam("size", 1).queryParam("page", 1).queryParam("sensorId", sensorA)
				.when().get("/api/predictions")
				.then().body("id", contains(older.toString()));
		given().queryParam("size", 500).when().get("/api/predictions").then().statusCode(400);
	}

	@Test
	void evaluatesOnceEvenIfEventIsDeliveredTwice() {
		UUID sensorId = UUID.randomUUID();
		UUID predictionId = insertPrediction(sensorId, "GRU", T0);
		insertValue(predictionId, 1, T0, "CO", 2.0, null, null);

		ObservationIngestedEvent event = event(sensorId, T0, new MeasurementValue("CO", 2.5, "VALID"));
		kafka.send(TOPIC, sensorId.toString(), event);
		kafka.send(TOPIC, sensorId.toString(), event);
		awaitProcessed(sendMarker(sensorId));

		List<Map<String, Object>> rows = jdbc.queryForList("SELECT observed_value, absolute_error FROM forecast_evaluation");
		assertThat(rows).hasSize(1);
		assertThat((Double) rows.getFirst().get("absolute_error")).isCloseTo(0.5, within(1e-9));
	}

	@Test
	void ignoresInvalidAndMissingValues() {
		UUID sensorId = UUID.randomUUID();
		UUID predictionId = insertPrediction(sensorId, "GRU", T0);
		insertValue(predictionId, 1, T0, "CO", 2.0, null, null);
		insertValue(predictionId, 1, T0, "T", 15.0, null, null);

		UUID eventId = send(event(sensorId, T0, new MeasurementValue("CO", 99.0, "OUT_OF_RANGE"),
				new MeasurementValue("T", null, "MISSING")));
		awaitProcessed(eventId);

		assertThat(jdbc.queryForObject("SELECT count(*) FROM forecast_evaluation", Integer.class)).isZero();
	}

	@Test
	void computesMaeAndRmsePerModelHorizonAndVariable() {
		UUID sensorId = UUID.randomUUID();
		UUID predictionId = insertPrediction(sensorId, "GRU", T0);
		double[] predicted = { 2.0, 3.0, 4.0 };
		double[] observed = { 2.5, 2.0, 4.0 };
		UUID last = null;
		for (int i = 0; i < 3; i++) {
			Instant target = T0.plus(i + 1, ChronoUnit.HOURS);
			insertValue(predictionId, 1, target, "CO", predicted[i], null, null);
			last = send(event(sensorId, target, new MeasurementValue("CO", observed[i], "VALID")));
		}
		awaitProcessed(last);

		JsonPath body = given().when().get("/api/predictions/evaluation")
				.then().statusCode(200).body("$", hasSize(1)).extract().jsonPath();
		assertThat(body.getString("[0].modelType")).isEqualTo("GRU");
		assertThat(body.getInt("[0].horizonHours")).isEqualTo(1);
		assertThat(body.getString("[0].variableCode")).isEqualTo("CO");
		assertThat(body.getInt("[0].count")).isEqualTo(3);
		assertThat(body.getDouble("[0].mae")).isCloseTo(0.5, within(1e-6));
		assertThat(body.getDouble("[0].rmse")).isCloseTo(Math.sqrt(1.25 / 3), within(1e-6));
		assertThat((Object) body.get("[0].intervalCoverage")).isNull();
	}

	@Test
	void computesIntervalCoverageForTarget() {
		UUID sensorId = UUID.randomUUID();
		UUID predictionId = insertPrediction(sensorId, "TRANSFORMER_MT", T0);
		double[] observed = { 2.0, 2.5, 1.5, 3.5 };
		UUID last = null;
		for (int i = 0; i < observed.length; i++) {
			Instant target = T0.plus(6 + i, ChronoUnit.HOURS);
			insertValue(predictionId, 6, target, "T", 2.0, 1.0, 3.0);
			last = send(event(sensorId, target, new MeasurementValue("T", observed[i], "VALID")));
		}
		awaitProcessed(last);

		given().when().get("/api/predictions/evaluation")
		.then()
				.statusCode(200)
				.body("$", hasSize(1))
				.body("[0].modelType", equalTo("TRANSFORMER_MT"))
				.body("[0].horizonHours", equalTo(6))
				.body("[0].count", equalTo(4))
				.body("[0].intervalCoverage", equalTo(0.75f));
	}

	@Test
	void listsModelsFromInference() {
		WIREMOCK.stubFor(get(urlPathEqualTo("/models")).willReturn(okJson("[" + UCI_METADATA + "]")));

		given().when().get("/api/models")
		.then()
				.statusCode(200)
				.body("$", hasSize(1))
				.body("[0].dataset", equalTo("UCI_AIR_QUALITY"))
				.body("[0].modelType", equalTo("GRU"))
				.body("[0].version", equalTo("uci-gru-3.1.1"))
				.body("[0].windowSize", equalTo(3))
				.body("[0].horizons", contains(1, 6, 24))
				.body("[0].target", equalTo("CO(GT)"))
				.body("[0].card.threshold_p90", equalTo(4.1f))
				.body("[0].card.conformal_q.6", equalTo(0.8f));
	}

	@Test
	void returns503WhenInferenceIsDown() {
		WIREMOCK.stubFor(get(urlPathEqualTo("/models")).willReturn(aResponse().withStatus(500)));

		given().when().get("/api/models")
				.then().statusCode(503).body("error", equalTo("Service Unavailable"));
	}

	private UUID insertPrediction(UUID sensorId, String modelType, Instant createdAt) {
		UUID requestId = UUID.randomUUID();
		UUID predictionId = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO prediction_request (id, sensor_id, dataset, model_type, trigger_type, requested_by, status)
				VALUES (?, ?, 'UCI_AIR_QUALITY', ?, 'MANUAL', 'test', 'COMPLETED')""",
				requestId, sensorId, modelType);
		jdbc.update("""
				INSERT INTO prediction (id, request_id, model_version, window_start, window_end, latency_ms, created_at)
				VALUES (?, ?, 'test-1.0', ?, ?, 10.0, ?)""",
				predictionId, requestId, ts(createdAt.minus(24, ChronoUnit.HOURS)), ts(createdAt), ts(createdAt));
		return predictionId;
	}

	private void insertValue(UUID predictionId, int horizon, Instant targetTime, String code, double value,
			Double lower, Double upper) {
		jdbc.update("""
				INSERT INTO predicted_value (prediction_id, horizon_hours, target_time, variable_code, value,
				                             lower_bound, upper_bound)
				VALUES (?, ?, ?, ?, ?, ?, ?)""",
				predictionId, horizon, ts(targetTime), code, value, lower, upper);
	}

	private static java.sql.Timestamp ts(Instant instant) {
		return java.sql.Timestamp.from(instant);
	}

	private static ObservationIngestedEvent event(UUID sensorId, Instant timestamp, MeasurementValue... values) {
		return new ObservationIngestedEvent(UUID.randomUUID(), Instant.now(), sensorId, "TEST", timestamp,
				List.of(values));
	}

	private UUID send(ObservationIngestedEvent event) {
		kafka.send(TOPIC, event.sensorId().toString(), event);
		return event.eventId();
	}

	// Same key, same partition: once the marker is processed, everything sent before it is too.
	private UUID sendMarker(UUID sensorId) {
		return send(event(sensorId, T0.minus(365, ChronoUnit.DAYS)));
	}

	private void awaitProcessed(UUID eventId) {
		long deadline = System.currentTimeMillis() + Duration.ofSeconds(30).toMillis();
		while (System.currentTimeMillis() < deadline) {
			Integer found = jdbc.queryForObject("SELECT count(*) FROM processed_event WHERE event_id = ?",
					Integer.class, eventId);
			if (found != null && found > 0) {
				return;
			}
			try {
				Thread.sleep(100);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
		throw new AssertionError("Event " + eventId + " was not processed");
	}

	private static final String UCI_METADATA = """
			{"dataset":"uci_air_quality","model_type":"gru","version":"uci-gru-3.1.1",
			 "variables":["PT08.S1(CO)","CO(GT)","T"],"window_size":3,"horizons":[1,6,24],
			 "mean":[1000.0,2.0,15.0],"std":[100.0,1.0,5.0],"trained_at":"2026-11-01T00:00:00Z",
			 "target":"CO(GT)","input_rows_required":4,"ffill_limit":3,"threshold_p90":4.10,
			 "tau_regression":3.5,"tau_probability":0.4,"residual_sigma_1h":0.42,
			 "conformal_q":{"1":0.5,"6":0.8,"24":1.1},"test_metrics":{}}""";

}
