package ma.emsi.ecosense.prediction.controller;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.github.tomakehurst.wiremock.WireMockServer;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import ma.emsi.ecosense.prediction.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false",
		"resilience4j.retry.instances.ai-inference.wait-duration=10ms" })
class PredictionRequestTest {

	private static final String TOPIC = "prediction.created";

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

	@Autowired
	CacheManager cacheManager;

	@Autowired
	CircuitBreakerRegistry circuitBreakers;

	@BeforeAll
	static void createTopic() throws Exception {
		try (AdminClient admin = AdminClient.create(
				Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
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
		WIREMOCK.stubFor(post(urlPathEqualTo("/token")).willReturn(okJson(SERVICE_TOKEN_RESPONSE)));
		cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
		circuitBreakers.circuitBreaker("ai-inference").reset();
		stubModel("uci_air_quality", "gru", UCI_METADATA);
		stubModel("jena_climate", "transformer_mt", JENA_METADATA);
	}

	@Test
	void createsPredictionWithBoundsOnTargetColumn() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("PT08.S1", "CO", "T"), UCI_ROWS, 1.0 / 12);
		stubPredict(UCI_PREDICTION);

		given()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", sensorId, "modelType", "GRU"))
		.when()
				.post("/api/predictions")
		.then()
				.statusCode(201)
				.body("id", notNullValue())
				.body("modelType", org.hamcrest.Matchers.equalTo("GRU"))
				.body("modelVersion", org.hamcrest.Matchers.equalTo("uci-gru-3.1.1"))
				.body("windowEnd", org.hamcrest.Matchers.equalTo("2005-02-18T12:00:00Z"))
				.body("exceedanceProbability", org.hamcrest.Matchers.equalTo(0.12f))
				.body("values", hasSize(9))
				.body("values.find { it.variableCode == 'CO' && it.horizonHours == 6 }.value",
						org.hamcrest.Matchers.equalTo(2.6f))
				.body("values.find { it.variableCode == 'CO' && it.horizonHours == 6 }.lowerBound",
						org.hamcrest.Matchers.equalTo(1.8f))
				.body("values.find { it.variableCode == 'CO' && it.horizonHours == 6 }.upperBound",
						org.hamcrest.Matchers.equalTo(3.4f))
				.body("values.find { it.variableCode == 'CO' && it.horizonHours == 6 }.targetTime",
						org.hamcrest.Matchers.equalTo("2005-02-18T18:00:00Z"))
				.body("values.find { it.variableCode == 'T' && it.horizonHours == 6 }.lowerBound", nullValue());

		WIREMOCK.verify(postRequestedFor(urlPathEqualTo("/predict"))
				.withRequestBody(matchingJsonPath("$.dataset", equalTo("uci_air_quality")))
				.withRequestBody(matchingJsonPath("$.model_type", equalTo("gru")))
				.withRequestBody(matchingJsonPath("$.timestamps[0]", equalTo("2005-02-18T09:00:00Z")))
				.withRequestBody(matchingJsonPath("$.rows", equalToJson(UCI_ROWS))));
		assertThat(status(sensorId)).isEqualTo("COMPLETED");
	}

	@Test
	void storesObservationCodesNotModelFeatureNames() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("PT08.S1", "CO", "T"), UCI_ROWS, 1.0 / 12);
		stubPredict(UCI_PREDICTION);

		given().contentType(ContentType.JSON).body(Map.of("sensorId", sensorId, "modelType", "GRU"))
				.when().post("/api/predictions").then().statusCode(201);

		List<Map<String, Object>> bounded = jdbc.queryForList("""
				SELECT pv.variable_code, pv.horizon_hours, pv.lower_bound, pv.upper_bound
				FROM predicted_value pv
				JOIN prediction p ON p.id = pv.prediction_id
				JOIN prediction_request r ON r.id = p.request_id
				WHERE r.sensor_id = ? AND pv.lower_bound IS NOT NULL""", sensorId);
		assertThat(bounded).hasSize(3)
				.allSatisfy(row -> assertThat(row.get("variable_code")).isEqualTo("CO"));
		Map<String, Object> sixHours = bounded.stream()
				.filter(row -> ((Number) row.get("horizon_hours")).intValue() == 6)
				.findFirst().orElseThrow();
		assertThat(sixHours).containsEntry("lower_bound", 1.8).containsEntry("upper_bound", 3.4);
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM predicted_value WHERE variable_code = 'CO(GT)'", Integer.class)).isZero();
	}

	@Test
	void transformerMtReturnsProbabilityForRequestedHorizons() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "JENA_CLIMATE", List.of("p", "T", "RH"), JENA_ROWS, 0.0);
		stubPredict(JENA_PREDICTION);

		given()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", sensorId, "modelType", "TRANSFORMER_MT", "horizons", List.of(6)))
		.when()
				.post("/api/predictions")
		.then()
				.statusCode(201)
				.body("modelType", org.hamcrest.Matchers.equalTo("TRANSFORMER_MT"))
				.body("exceedanceProbability", org.hamcrest.Matchers.equalTo(0.73f))
				.body("values", hasSize(3))
				.body("values.horizonHours", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.equalTo(6)))
				.body("values.find { it.variableCode == 'T' }.lowerBound", org.hamcrest.Matchers.equalTo(18.9f))
				.body("values.find { it.variableCode == 'p' }.lowerBound", nullValue());

		WIREMOCK.verify(postRequestedFor(urlPathEqualTo("/predict"))
				.withRequestBody(matchingJsonPath("$.dataset", equalTo("jena_climate")))
				.withRequestBody(matchingJsonPath("$.model_type", equalTo("transformer_mt"))));
	}

	@Test
	void rejectsWindowWithTooManyMissingValues() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("PT08.S1", "CO", "T"), MISSING_ROWS, 5.0 / 12);

		given().contentType(ContentType.JSON).body(Map.of("sensorId", sensorId, "modelType", "GRU"))
		.when()
				.post("/api/predictions")
		.then()
				.statusCode(422)
				.body("status", org.hamcrest.Matchers.equalTo(422))
				.body("path", org.hamcrest.Matchers.equalTo("/api/predictions"));

		WIREMOCK.verify(0, postRequestedFor(urlPathEqualTo("/predict")));
		assertThat(status(sensorId)).isEqualTo("FAILED");
	}

	@Test
	void rejectsSensorIncompatibleWithModel() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("CO", "T"),
				"[[2.0,14.0],[2.1,14.5],[2.2,15.0],[2.3,15.5]]", 0.0);

		given().contentType(ContentType.JSON).body(Map.of("sensorId", sensorId, "modelType", "GRU"))
				.when().post("/api/predictions")
				.then().statusCode(422)
				.body("message", org.hamcrest.Matchers.equalTo("Capteur non compatible avec le modèle"));

		assertThat(status(sensorId)).isEqualTo("FAILED");
	}

	@Test
	void returns503AndOpensCircuitWhenInferenceIsDown() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("PT08.S1", "CO", "T"), UCI_ROWS, 1.0 / 12);
		WIREMOCK.stubFor(post(urlPathEqualTo("/predict")).willReturn(aResponse().withStatus(500)));
		CircuitBreaker breaker = circuitBreakers.circuitBreaker("ai-inference");

		for (int i = 0; i < 5 && breaker.getState() != CircuitBreaker.State.OPEN; i++) {
			given().contentType(ContentType.JSON).body(Map.of("sensorId", sensorId, "modelType", "GRU"))
					.when().post("/api/predictions")
					.then().statusCode(503)
					.body("error", org.hamcrest.Matchers.equalTo("Service Unavailable"));
		}
		assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

		int callsBefore = WIREMOCK.findAll(postRequestedFor(urlPathEqualTo("/predict"))).size();
		given().contentType(ContentType.JSON).body(Map.of("sensorId", sensorId, "modelType", "GRU"))
				.when().post("/api/predictions")
				.then().statusCode(503);
		assertThat(WIREMOCK.findAll(postRequestedFor(urlPathEqualTo("/predict")))).hasSize(callsBefore);
		assertThat(jdbc.queryForList("SELECT status FROM prediction_request WHERE sensor_id = ?", String.class,
				sensorId)).isNotEmpty().allMatch("FAILED"::equals);
		assertThat(events(sensorId, Duration.ofSeconds(2))).isEmpty();
	}

	@Test
	void publishesEventOnceAfterCommit() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("PT08.S1", "CO", "T"), UCI_ROWS, 1.0 / 12);
		stubPredict(UCI_PREDICTION);

		String predictionId = given().contentType(ContentType.JSON)
				.body(Map.of("sensorId", sensorId, "modelType", "GRU"))
				.when().post("/api/predictions")
				.then().statusCode(201)
				.extract().path("id");

		List<ConsumerRecord<String, String>> records = events(sensorId, Duration.ofSeconds(15));
		assertThat(records).hasSize(1);
		JsonPath event = new JsonPath(records.getFirst().value());
		assertThat(event.getString("eventId")).isNotBlank();
		assertThat(event.getString("predictionId")).isEqualTo(predictionId);
		assertThat(event.getString("modelType")).isEqualTo("GRU");
		assertThat(event.getDouble("residualSigma1h")).isEqualTo(0.42);
		assertThat(event.getDouble("exceedanceProbability")).isEqualTo(0.12);
		assertThat(event.getList("values")).hasSize(9);
		assertThat(event.getDouble("values.find { it.variableCode == 'CO' && it.horizonHours == 1 }.upperBound"))
				.isEqualTo(2.6);
	}

	private String status(UUID sensorId) {
		return jdbc.queryForObject("SELECT status FROM prediction_request WHERE sensor_id = ?", String.class,
				sensorId);
	}

	// Waits until a first event for the sensor shows up, then a little longer to catch duplicates.
	private List<ConsumerRecord<String, String>> events(UUID sensorId, Duration timeout) {
		Properties props = new Properties();
		props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
		props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
		props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
		props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
		List<ConsumerRecord<String, String>> found = new ArrayList<>();
		try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
			consumer.subscribe(List.of(TOPIC));
			long deadline = System.currentTimeMillis() + timeout.toMillis();
			while (System.currentTimeMillis() < deadline) {
				for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(250))) {
					if (sensorId.toString().equals(record.key())) {
						found.add(record);
					}
				}
				if (!found.isEmpty()) {
					deadline = Math.min(deadline, System.currentTimeMillis() + 2000);
				}
			}
		}
		return found;
	}

	private static void stubModel(String dataset, String model, String body) {
		WIREMOCK.stubFor(get(urlPathEqualTo("/models/" + dataset + "/" + model)).willReturn(okJson(body)));
	}

	private static void stubPredict(String body) {
		WIREMOCK.stubFor(post(urlPathEqualTo("/predict")).willReturn(okJson(body)));
	}

	private static void stubWindow(UUID sensorId, String dataset, List<String> variables, String rows,
			double missingRatio) {
		List<String> timestamps = List.of("2005-02-18T09:00:00Z", "2005-02-18T10:00:00Z", "2005-02-18T11:00:00Z",
				"2005-02-18T12:00:00Z");
		String vars = variables.stream().map(v -> "\"" + v + "\"").reduce((a, b) -> a + "," + b).orElse("");
		String full = """
				{"sensorId":"%s","dataset":"%s","variables":[%s],
				 "timestamps":["%s"],"values":%s,"complete":%s,"missingRatio":%s}"""
				.formatted(sensorId, dataset, vars, String.join("\",\"", timestamps), rows, missingRatio == 0,
						missingRatio);
		String probe = """
				{"sensorId":"%s","dataset":"%s","variables":[%s],
				 "timestamps":["2005-02-18T12:00:00Z"],"values":[[%s]],"complete":false,"missingRatio":0.0}"""
				.formatted(sensorId, dataset, vars, String.join(",", variables.stream().map(v -> "1.0").toList()));
		WIREMOCK.stubFor(get(urlPathEqualTo("/api/observations/window"))
				.withQueryParam("sensorId", equalTo(sensorId.toString()))
				.withQueryParam("size", equalTo("1"))
				.willReturn(okJson(probe)));
		WIREMOCK.stubFor(get(urlPathEqualTo("/api/observations/window"))
				.withQueryParam("sensorId", equalTo(sensorId.toString()))
				.withQueryParam("size", equalTo("4"))
				.willReturn(okJson(full)));
	}

	private static final String UCI_ROWS = "[[1050.0,2.0,14.0],[1060.0,2.1,null],[1070.0,2.2,15.0],[1080.0,2.3,15.5]]";

	private static final String MISSING_ROWS = "[[1050.0,null,14.0],[null,null,null],[1070.0,null,15.0],[1080.0,2.3,15.5]]";

	private static final String JENA_ROWS = "[[990.1,18.0,70.0],[990.2,18.4,69.0],[990.3,18.9,68.0],[990.4,19.2,67.0]]";

	private static final String UCI_METADATA = """
			{"dataset":"uci_air_quality","model_type":"gru","version":"uci-gru-3.1.1",
			 "variables":["PT08.S1(CO)","CO(GT)","T"],"window_size":3,"horizons":[1,6,24],
			 "mean":[1000.0,2.0,15.0],"std":[100.0,1.0,5.0],"trained_at":"2026-11-01T00:00:00Z",
			 "target":"CO(GT)","input_rows_required":4,"ffill_limit":3,"threshold_p90":4.10,
			 "tau_regression":3.5,"tau_probability":0.4,"residual_sigma_1h":0.42,
			 "conformal_q":{"1":0.5,"6":0.8,"24":1.1},"test_metrics":{}}""";

	private static final String UCI_PREDICTION = """
			{"dataset":"uci_air_quality","model_type":"gru","model_version":"uci-gru-3.1.1",
			 "horizons":[1,6,24],"variables":["PT08.S1(CO)","CO(GT)","T"],
			 "values":[[1090.0,2.1,15.8],[1100.0,2.6,16.4],[1110.0,3.0,17.0]],
			 "intervals":[{"horizon":1,"variable":"CO(GT)","lower":1.6,"upper":2.6,"coverage":0.9},
			              {"horizon":6,"variable":"CO(GT)","lower":1.8,"upper":3.4,"coverage":0.9},
			              {"horizon":24,"variable":"CO(GT)","lower":1.9,"upper":4.1,"coverage":0.9}],
			 "exceedance_probability":0.12,"latency_ms":35.5}""";

	private static final String JENA_METADATA = """
			{"dataset":"jena_climate","model_type":"transformer_mt","version":"jena-tmt-3.1.1",
			 "variables":["p (mbar)","T (degC)","rh (%)"],"window_size":3,"horizons":[1,6,24],
			 "mean":[990.0,10.0,75.0],"std":[8.0,8.0,16.0],"trained_at":"2026-11-01T00:00:00Z",
			 "target":"T (degC)","input_rows_required":4,"ffill_limit":3,"threshold_p90":20.24,
			 "tau_regression":19.5,"tau_probability":0.5,"residual_sigma_1h":0.31,
			 "conformal_q":{"1":0.4,"6":0.9,"24":1.6},"test_metrics":{}}""";

	private static final String JENA_PREDICTION = """
			{"dataset":"jena_climate","model_type":"transformer_mt","model_version":"jena-tmt-3.1.1",
			 "horizons":[1,6,24],"variables":["p (mbar)","T (degC)","rh (%)"],
			 "values":[[990.5,19.5,66.0],[990.8,20.1,64.0],[991.0,17.0,72.0]],
			 "intervals":[{"horizon":1,"variable":"T (degC)","lower":19.1,"upper":19.9,"coverage":0.9},
			              {"horizon":6,"variable":"T (degC)","lower":18.9,"upper":21.3,"coverage":0.9},
			              {"horizon":24,"variable":"T (degC)","lower":15.4,"upper":18.6,"coverage":0.9}],
			 "exceedance_probability":0.73,"latency_ms":41.0}""";

	@Test
	void rejectsRequestWithoutToken() {
		given().auth().none()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", UUID.randomUUID(), "modelType", "GRU"))
		.when()
				.post("/api/predictions")
		.then()
				.statusCode(401)
				.body("status", org.hamcrest.Matchers.equalTo(401))
				.body("path", org.hamcrest.Matchers.equalTo("/api/predictions"));
	}

	@Test
	void viewerCannotCreatePrediction() {
		given().auth().oauth2(TestJwt.token("VIEWER"))
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", UUID.randomUUID(), "modelType", "GRU"))
		.when()
				.post("/api/predictions")
		.then()
				.statusCode(403)
				.body("error", org.hamcrest.Matchers.equalTo("Forbidden"));
	}

	@Test
	void analystCreatesPredictionAndWindowCallCarriesServiceToken() {
		UUID sensorId = UUID.randomUUID();
		stubWindow(sensorId, "UCI_AIR_QUALITY", List.of("PT08.S1", "CO", "T"), UCI_ROWS, 1.0 / 12);
		stubPredict(UCI_PREDICTION);

		given().auth().oauth2(TestJwt.token("ANALYST"))
				.contentType(ContentType.JSON)
				.body(Map.of("sensorId", sensorId, "modelType", "GRU"))
		.when()
				.post("/api/predictions")
		.then()
				.statusCode(201);

		WIREMOCK.verify(getRequestedFor(urlPathEqualTo("/api/observations/window"))
				.withHeader("Authorization", equalTo("Bearer service-token")));
	}

}
