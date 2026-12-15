package ma.emsi.ecosense.alert.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.notNullValue;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import ma.emsi.ecosense.alert.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
@ActiveProfiles("test")
@Testcontainers
class AlertRuleControllerTest {

	@Container
	@ServiceConnection
	static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

	@LocalServerPort
	int port;

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		RestAssured.requestSpecification = TestJwt.as("ADMIN");
	}

	@Test
	void defaultRulesAreSeededOnStartup() {
		given()
				.when().get("/api/alert-rules")
				.then().statusCode(200)
				.body("name", hasItems("Seed CO threshold", "Seed CO early warning"))
				.body("find { it.name == 'Seed CO early warning' }.probabilityMin", equalTo(0.43f));
	}

	@Test
	void createReturnsRuleAndListContainsIt() {
		Map<String, Object> rule = thresholdRule();
		String id = given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(201)
				.body("id", notNullValue())
				.body("type", equalTo("THRESHOLD"))
				.body("sensorId", equalTo(rule.get("sensorId")))
				.body("threshold", equalTo(20.24f))
				.body("enabled", equalTo(true))
				.body("createdAt", notNullValue())
				.extract().path("id");

		given()
				.when().get("/api/alert-rules")
				.then().statusCode(200)
				.body("id", hasItems(id));
	}

	@Test
	void updateReplacesRule() {
		String id = create(thresholdRule());
		Map<String, Object> changed = thresholdRule();
		changed.put("threshold", 25.0);
		changed.put("severity", "CRITICAL");

		given().contentType(ContentType.JSON).body(changed)
				.when().put("/api/alert-rules/{id}", id)
				.then().statusCode(200)
				.body("id", equalTo(id))
				.body("threshold", equalTo(25.0f))
				.body("severity", equalTo("CRITICAL"))
				.body("createdAt", notNullValue());
	}

	@Test
	void updateUnknownRuleReturns404() {
		given().contentType(ContentType.JSON).body(thresholdRule())
				.when().put("/api/alert-rules/{id}", "missing")
				.then().statusCode(404)
				.body("status", equalTo(404))
				.body("path", equalTo("/api/alert-rules/missing"));
	}

	@Test
	void patchEnabledTogglesRule() {
		String id = create(thresholdRule());

		given().when().patch("/api/alert-rules/{id}/enabled", id)
				.then().statusCode(200)
				.body("enabled", equalTo(false));
		given().when().patch("/api/alert-rules/{id}/enabled", id)
				.then().statusCode(200)
				.body("enabled", equalTo(true));
	}

	@Test
	void patchUnknownRuleReturns404() {
		given().when().patch("/api/alert-rules/{id}/enabled", "missing")
				.then().statusCode(404)
				.body("error", equalTo("Not Found"));
	}

	@Test
	void thresholdRuleWithoutThresholdIsRejected() {
		Map<String, Object> rule = thresholdRule();
		rule.remove("threshold");

		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(400)
				.body("status", equalTo(400))
				.body("message", containsString("threshold"))
				.body("path", equalTo("/api/alert-rules"));
	}

	@Test
	void earlyWarningNeedsProbabilityBetweenZeroAndOne() {
		Map<String, Object> rule = baseRule("EARLY_WARNING", "PREDICTION");
		rule.put("horizonHours", 6);
		rule.put("probabilityMin", 1.0);

		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(400)
				.body("message", containsString("probabilityMin"));

		rule.put("probabilityMin", 0.43);
		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(201);
	}

	@Test
	void modelDriftNeedsRatioAboveOneAndWindowOfOneDay() {
		Map<String, Object> rule = baseRule("MODEL_DRIFT", "OBSERVATION");
		rule.put("driftRatio", 1.5);
		rule.put("driftWindowHours", 12);

		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(400)
				.body("message", containsString("driftWindowHours"));

		rule.put("driftRatio", 1.0);
		rule.put("driftWindowHours", 72);
		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(400)
				.body("message", containsString("driftRatio"));

		rule.put("driftRatio", 1.5);
		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(201)
				.body("driftRatio", equalTo(1.5f))
				.body("driftWindowHours", equalTo(72));
	}

	@Test
	void missingRequiredFieldIsRejected() {
		Map<String, Object> rule = thresholdRule();
		rule.remove("sensorId");

		given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(400)
				.body("message", containsString("sensorId"));
	}

	private String create(Map<String, Object> rule) {
		return given().contentType(ContentType.JSON).body(rule)
				.when().post("/api/alert-rules")
				.then().statusCode(201)
				.extract().path("id");
	}

	private static Map<String, Object> thresholdRule() {
		Map<String, Object> rule = baseRule("THRESHOLD", "OBSERVATION");
		rule.put("operator", "GREATER_THAN");
		rule.put("threshold", 20.24);
		return rule;
	}

	private static Map<String, Object> baseRule(String type, String source) {
		Map<String, Object> rule = new HashMap<>();
		rule.put("name", type + " rule");
		rule.put("type", type);
		rule.put("sensorId", UUID.randomUUID().toString());
		rule.put("variableCode", "T");
		rule.put("source", source);
		rule.put("severity", "WARNING");
		rule.put("enabled", true);
		return rule;
	}

	@Test
	void rulesRequireAnalystToReadAndAdminToWrite() {
		given().auth().none().when().get("/api/alert-rules").then()
				.statusCode(401)
				.body("status", org.hamcrest.Matchers.equalTo(401));
		given().auth().oauth2(TestJwt.token("VIEWER")).when().get("/api/alert-rules").then()
				.statusCode(403)
				.body("error", org.hamcrest.Matchers.equalTo("Forbidden"));
		given().auth().oauth2(TestJwt.token("ANALYST")).when().get("/api/alert-rules").then().statusCode(200);
		given().auth().oauth2(TestJwt.token("ANALYST")).when().patch("/api/alert-rules/{id}/enabled", "any-id")
				.then().statusCode(403);
	}

}
