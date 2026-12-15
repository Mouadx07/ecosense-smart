package ma.emsi.ecosense.alert.controller;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;
import ma.emsi.ecosense.alert.repository.AlertRepository;
import ma.emsi.ecosense.alert.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
@ActiveProfiles("test")
@Testcontainers
class AlertControllerTest {

	private static final Instant EVENT_TIME = Instant.parse("2026-12-01T10:00:00Z");

	@Container
	@ServiceConnection
	static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

	@LocalServerPort
	int port;

	@Autowired
	AlertRepository alerts;

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		RestAssured.requestSpecification = TestJwt.as("ADMIN");
	}

	@Test
	void searchFiltersBySensorStatusAndPeriod() {
		UUID sensorId = UUID.randomUUID();
		Alert open = save(sensorId, EVENT_TIME);
		Alert acknowledged = save(sensorId, EVENT_TIME.plusSeconds(3600));
		acknowledged.acknowledge("analyst");
		alerts.save(acknowledged);
		save(UUID.randomUUID(), EVENT_TIME);

		given().queryParam("sensorId", sensorId.toString())
				.when().get("/api/alerts")
				.then().statusCode(200)
				.body("$", hasSize(2))
				.body("[0].id", equalTo(acknowledged.getId()));

		given().queryParam("sensorId", sensorId.toString()).queryParam("status", "OPEN")
				.when().get("/api/alerts")
				.then().statusCode(200)
				.body("id", equalTo(List.of(open.getId())));

		given().queryParam("sensorId", sensorId.toString())
				.queryParam("from", EVENT_TIME.plusSeconds(1800).toString())
				.queryParam("to", EVENT_TIME.plusSeconds(7200).toString())
				.when().get("/api/alerts")
				.then().statusCode(200)
				.body("id", equalTo(List.of(acknowledged.getId())));

		given().queryParam("sensorId", sensorId.toString()).queryParam("size", 1).queryParam("page", 1)
				.when().get("/api/alerts")
				.then().statusCode(200)
				.body("id", equalTo(List.of(open.getId())));
	}

	@Test
	void searchRejectsInvalidParameters() {
		given().queryParam("status", "UNKNOWN")
				.when().get("/api/alerts")
				.then().statusCode(400)
				.body("status", equalTo(400));
	}

	@Test
	void findByIdReturnsAlertWithHistory() {
		Alert alert = save(UUID.randomUUID(), EVENT_TIME);

		given()
				.when().get("/api/alerts/{id}", alert.getId())
				.then().statusCode(200)
				.body("id", equalTo(alert.getId()))
				.body("ruleId", equalTo("rule-1"))
				.body("type", equalTo("THRESHOLD"))
				.body("status", equalTo("OPEN"))
				.body("observedValue", equalTo(4.6f))
				.body("raisedAt", notNullValue())
				.body("history", hasSize(1))
				.body("history[0].status", equalTo("OPEN"))
				.body("history[0].changedBy", equalTo("system"));
	}

	@Test
	void findByIdReturns404ForUnknownAlert() {
		given()
				.when().get("/api/alerts/{id}", "missing")
				.then().statusCode(404)
				.body("status", equalTo(404))
				.body("path", equalTo("/api/alerts/missing"));
	}

	@Test
	void acknowledgeOpenAlertThenConflictOnSecondCall() {
		Alert alert = save(UUID.randomUUID(), EVENT_TIME);

		given().contentType(ContentType.JSON).body(Map.of("comment", "vu"))
				.when().patch("/api/alerts/{id}/acknowledge", alert.getId())
				.then().statusCode(200)
				.body("status", equalTo("ACKNOWLEDGED"))
				.body("history", hasSize(2))
				.body("history[1].status", equalTo("ACKNOWLEDGED"))
				.body("history[1].comment", equalTo("vu"))
				.body("history[1].changedBy", notNullValue());

		given().contentType(ContentType.JSON).body(Map.of())
				.when().patch("/api/alerts/{id}/acknowledge", alert.getId())
				.then().statusCode(409)
				.body("status", equalTo(409))
				.body("error", equalTo("Conflict"));
	}

	@Test
	void acknowledgeUnknownAlertReturns404() {
		given().contentType(ContentType.JSON).body(Map.of())
				.when().patch("/api/alerts/{id}/acknowledge", "missing")
				.then().statusCode(404);
	}

	@Test
	void streamReceivesStatusChange() throws Exception {
		Alert alert = save(UUID.randomUUID(), EVENT_TIME);
		HttpClient client = HttpClient.newHttpClient();
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/alerts/stream"))
				.header("Accept", "text/event-stream")
				.header("Authorization", "Bearer " + TestJwt.token("VIEWER"))
				.GET().build();
		HttpResponse<Stream<String>> response = client.send(request, HttpResponse.BodyHandlers.ofLines());
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
				type -> assertThat(type).startsWith("text/event-stream"));

		try (Stream<String> lines = response.body()) {
			CompletableFuture<String> received = CompletableFuture.supplyAsync(() -> lines
					.filter(line -> line.startsWith("data:") && line.contains(alert.getId()))
					.findFirst()
					.orElse(""));

			given().contentType(ContentType.JSON).body(Map.of())
					.when().patch("/api/alerts/{id}/acknowledge", alert.getId())
					.then().statusCode(200);

			assertThat(received.get(10, TimeUnit.SECONDS)).contains("\"status\":\"ACKNOWLEDGED\"");
		}
	}

	private Alert save(UUID sensorId, Instant eventTime) {
		Alert alert = new Alert();
		alert.setRuleId("rule-1");
		alert.setSensorId(sensorId);
		alert.setVariableCode("CO");
		alert.setType(RuleType.THRESHOLD);
		alert.setSeverity(Severity.WARNING);
		alert.setSource(EventSource.OBSERVATION);
		alert.setEventTime(eventTime);
		alert.setObservedValue(4.6);
		alert.setThresholdValue(4.10);
		alert.open(eventTime.plusSeconds(5));
		return alerts.save(alert);
	}

}
