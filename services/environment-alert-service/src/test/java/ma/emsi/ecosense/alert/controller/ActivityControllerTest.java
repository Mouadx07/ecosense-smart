package ma.emsi.ecosense.alert.controller;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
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
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent.MeasurementValue;
import ma.emsi.ecosense.alert.service.ActivityService;
import ma.emsi.ecosense.alert.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
@ActiveProfiles("test")
@Testcontainers
class ActivityControllerTest {

	@Container
	@ServiceConnection
	static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

	@LocalServerPort
	int port;

	@Autowired
	ActivityService activityService;

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		RestAssured.requestSpecification = TestJwt.as("ADMIN");
	}

	@Test
	void recentReturnsNewestFirstWithinLimit() {
		ObservationIngestedEvent first = observation();
		ObservationIngestedEvent second = observation();
		activityService.recordObservation(first);
		activityService.recordObservation(second);

		given().queryParam("limit", 2)
				.when().get("/api/activity/recent")
				.then().statusCode(200)
				.body("$", hasSize(2))
				.body("[0].eventId", equalTo(second.eventId().toString()))
				.body("[0].type", equalTo("OBSERVATION"))
				.body("[0].topic", equalTo("observation.ingested"))
				.body("[0].valueCount", equalTo(1))
				.body("[1].eventId", equalTo(first.eventId().toString()));

		given().when().get("/api/activity/recent")
				.then().statusCode(200)
				.body("size()", lessThanOrEqualTo(20));
	}

	@Test
	void recentRejectsLimitOutOfRange() {
		given().queryParam("limit", 0)
				.when().get("/api/activity/recent")
				.then().statusCode(400)
				.body("status", equalTo(400))
				.body("path", equalTo("/api/activity/recent"))
				.body("message", notNullValue());

		given().queryParam("limit", 201)
				.when().get("/api/activity/recent")
				.then().statusCode(400);
	}

	@Test
	void streamReceivesActivity() throws Exception {
		ObservationIngestedEvent event = observation();
		HttpClient client = HttpClient.newHttpClient();
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/activity/stream"))
				.header("Accept", "text/event-stream")
				.header("Authorization", "Bearer " + TestJwt.token("VIEWER"))
				.GET().build();
		HttpResponse<Stream<String>> response = client.send(request, HttpResponse.BodyHandlers.ofLines());
		assertThat(response.statusCode()).isEqualTo(200);

		try (Stream<String> lines = response.body()) {
			CompletableFuture<List<String>> received = CompletableFuture.supplyAsync(() -> lines
					.dropWhile(line -> !line.equals("event:activity"))
					.limit(3)
					.toList());

			activityService.recordObservation(event);

			assertThat(String.join("\n", received.get(10, TimeUnit.SECONDS)))
					.contains("id:" + event.eventId())
					.contains("\"type\":\"OBSERVATION\"")
					.contains("\"stationCode\":\"AIRQ\"");
		}
	}

	private static ObservationIngestedEvent observation() {
		return new ObservationIngestedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), "AIRQ",
				Instant.parse("2026-12-01T10:00:00Z"), List.of(new MeasurementValue("CO", 2.1, "VALID")));
	}

	@Test
	void recentActivityRequiresToken() {
		given().auth().none().when().get("/api/activity/recent").then().statusCode(401);
		given().auth().oauth2(TestJwt.token("VIEWER")).when().get("/api/activity/recent").then().statusCode(200);
	}

}
