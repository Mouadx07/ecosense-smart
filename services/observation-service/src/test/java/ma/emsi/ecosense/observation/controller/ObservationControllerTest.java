package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.restassured.http.ContentType;

class ObservationControllerTest extends AbstractApiTest {

	private static final String AIRQ_SENSOR_ID = "20000000-0000-0000-0000-000000000002";

	@Autowired
	JdbcTemplate jdbc;

	private static Map<String, Object> value(String code, Double value) {
		Map<String, Object> v = new HashMap<>();
		v.put("variableCode", code);
		v.put("value", value);
		return v;
	}

	private static Map<String, Object> batch(String sensorCode, String timestamp, List<Map<String, Object>> values) {
		return Map.of("sensorCode", sensorCode, "timestamp", timestamp, "values", values);
	}

	@Test
	void ingestsBatchAndFlagsValues() {
		given()
				.contentType(ContentType.JSON)
				.body(batch("AIRQ-01", "2004-03-10T18:00:00Z", List.of(
						value("CO", 2.6), value("NO2", 900.0), value("C6H6", -200.0), value("NOx", null))))
		.when()
				.post("/api/observations")
		.then()
				.statusCode(201)
				.body("sensorId", equalTo(AIRQ_SENSOR_ID))
				.body("timestamp", equalTo("2004-03-10T18:00:00Z"))
				.body("accepted", equalTo(4))
				.body("flagged", equalTo(3))
				.body("measurements", hasSize(4))
				.body("measurements.find { it.variableCode == 'CO' }.quality", equalTo("VALID"))
				.body("measurements.find { it.variableCode == 'CO' }.source", equalTo("STREAM"))
				.body("measurements.find { it.variableCode == 'NO2' }.quality", equalTo("OUT_OF_RANGE"))
				.body("measurements.find { it.variableCode == 'NO2' }.value", equalTo(900.0f))
				.body("measurements.find { it.variableCode == 'C6H6' }.quality", equalTo("MISSING"))
				.body("measurements.find { it.variableCode == 'C6H6' }.value", nullValue())
				.body("measurements.find { it.variableCode == 'NOx' }.quality", equalTo("MISSING"));
	}

	@Test
	void repeatedBatchIsIdempotent() {
		String time = "2004-03-10T19:00:00Z";
		Map<String, Object> body = batch("AIRQ-01", time, List.of(value("CO", 2.0), value("T", 13.6)));

		given().contentType(ContentType.JSON).body(body)
		.when().post("/api/observations")
		.then().statusCode(201).body("accepted", equalTo(2));

		given()
				.contentType(ContentType.JSON)
				.body(body)
		.when()
				.post("/api/observations")
		.then()
				.statusCode(201)
				.body("accepted", equalTo(0))
				.body("flagged", equalTo(0))
				.body("measurements", hasSize(0));

		Integer rows = jdbc.queryForObject(
				"SELECT count(*) FROM measurement WHERE sensor_id = ?::uuid AND time = ?", Integer.class,
				AIRQ_SENSOR_ID, Timestamp.from(Instant.parse(time)));
		assertThat(rows).isEqualTo(2);
	}

	@Test
	void partiallyStoredBatchOnlyAddsNewValues() {
		String time = "2004-03-10T20:00:00Z";
		given().contentType(ContentType.JSON).body(batch("AIRQ-01", time, List.of(value("CO", 2.2))))
		.when().post("/api/observations")
		.then().statusCode(201);

		given()
				.contentType(ContentType.JSON)
				.body(batch("AIRQ-01", time, List.of(value("CO", 2.2), value("RH", 48.0))))
		.when()
				.post("/api/observations")
		.then()
				.statusCode(201)
				.body("accepted", equalTo(1))
				.body("measurements[0].variableCode", equalTo("RH"));
	}

	@Test
	void unknownSensorReturns404() {
		given()
				.contentType(ContentType.JSON)
				.body(batch("NOPE-01", "2004-03-10T18:00:00Z", List.of(value("CO", 2.6))))
		.when()
				.post("/api/observations")
		.then()
				.statusCode(404)
				.body("status", equalTo(404))
				.body("path", equalTo("/api/observations"));
	}

	@Test
	void variableNotMeasuredBySensorReturns400() {
		given()
				.contentType(ContentType.JSON)
				.body(batch("AIRQ-01", "2004-03-10T18:00:00Z", List.of(value("wv", 3.0))))
		.when()
				.post("/api/observations")
		.then()
				.statusCode(400)
				.body("message", containsString("wv"));
	}

	@Test
	void invalidBodyReturns400() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("sensorCode", "AIRQ-01", "values", List.of()))
		.when()
				.post("/api/observations")
		.then()
				.statusCode(400)
				.body("status", equalTo(400))
				.body("message", containsString("timestamp"));
	}

}
