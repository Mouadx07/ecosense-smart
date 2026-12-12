package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.restassured.path.json.JsonPath;

class ObservationQueryTest extends AbstractApiTest {

	private static final String SENSOR_ID = "20000000-0000-0000-0000-000000000099";
	private static final String T_ID = "30000000-0000-0000-0000-000000000002";
	private static final String RH_ID = "30000000-0000-0000-0000-000000000003";

	@Autowired
	JdbcTemplate jdbc;

	@BeforeEach
	void seed() {
		Integer exists = jdbc.queryForObject("SELECT count(*) FROM sensor WHERE id = ?::uuid", Integer.class, SENSOR_ID);
		if (exists > 0) {
			return;
		}
		jdbc.update("INSERT INTO sensor (id, station_id, code, name, status) VALUES (?::uuid, ?::uuid, 'QRY-01', 'Query sensor', 'ACTIVE')",
				SENSOR_ID, JENA_STATION_ID);
		jdbc.update("INSERT INTO sensor_variable (sensor_id, variable_id, position) VALUES (?::uuid, ?::uuid, 0), (?::uuid, ?::uuid, 1)",
				SENSOR_ID, T_ID, SENSOR_ID, RH_ID);
		insert("00:00", T_ID, 10.0, "VALID");
		insert("00:00", RH_ID, 50.0, "VALID");
		insert("01:00", T_ID, 11.0, "VALID");
		insert("01:00", RH_ID, null, "MISSING");
		insert("03:00", T_ID, 13.0, "OUT_OF_RANGE");
		insert("03:00", RH_ID, 53.0, "VALID");
		insert("04:00", T_ID, 14.0, "VALID");
		insert("04:00", RH_ID, 54.0, "VALID");
		insert("05:00", T_ID, 15.0, "VALID");
		insert("05:00", RH_ID, 55.0, "VALID");
		insert("05:10", T_ID, 99.0, "VALID");
	}

	private void insert(String hour, String variableId, Double value, String quality) {
		jdbc.update("INSERT INTO measurement (time, sensor_id, variable_id, value, quality, source) VALUES (?, ?::uuid, ?::uuid, ?, ?, 'STREAM')",
				Timestamp.from(at(hour)), SENSOR_ID, variableId, value, quality);
	}

	private static Instant at(String hour) {
		return Instant.parse("2010-06-01T" + hour + ":00Z");
	}

	@Test
	void findsMeasurementById() {
		given()
		.when()
				.get("/api/observations/{id}", SENSOR_ID + ":T:2010-06-01T04:00:00Z")
		.then()
				.statusCode(200)
				.body("sensorId", equalTo(SENSOR_ID))
				.body("variableCode", equalTo("T"))
				.body("time", equalTo("2010-06-01T04:00:00Z"))
				.body("value", equalTo(14.0f))
				.body("quality", equalTo("VALID"));
	}

	@Test
	void unknownMeasurementReturns404() {
		given().when().get("/api/observations/{id}", SENSOR_ID + ":T:2010-06-01T02:00:00Z")
		.then().statusCode(404).body("status", equalTo(404));

		given().when().get("/api/observations/{id}", "not-an-id")
		.then().statusCode(404);
	}

	@Test
	void searchesPagedByVariableAndRange() {
		given()
				.queryParam("sensorId", SENSOR_ID)
				.queryParam("variable", "T")
				.queryParam("from", "2010-06-01T00:00:00Z")
				.queryParam("to", "2010-06-01T06:00:00Z")
				.queryParam("size", 3)
		.when()
				.get("/api/observations")
		.then()
				.statusCode(200)
				.body("$", hasSize(3))
				.body("time", contains("2010-06-01T05:10:00Z", "2010-06-01T05:00:00Z", "2010-06-01T04:00:00Z"));

		given()
				.queryParam("sensorId", SENSOR_ID)
				.queryParam("variable", "T")
				.queryParam("from", "2010-06-01T00:00:00Z")
				.queryParam("to", "2010-06-01T06:00:00Z")
				.queryParam("size", 3)
				.queryParam("page", 1)
		.when()
				.get("/api/observations")
		.then()
				.statusCode(200)
				.body("time", contains("2010-06-01T03:00:00Z", "2010-06-01T01:00:00Z", "2010-06-01T00:00:00Z"))
				.body("[0].quality", equalTo("OUT_OF_RANGE"));
	}

	@Test
	void invalidSearchRangeReturns400() {
		given()
				.queryParam("from", "2010-06-02T00:00:00Z")
				.queryParam("to", "2010-06-01T00:00:00Z")
		.when()
				.get("/api/observations")
		.then()
				.statusCode(400);
	}

	@Test
	void aggregatesTrendsPerBucket() {
		JsonPath json = given()
				.queryParam("sensorId", SENSOR_ID)
				.queryParam("variable", "RH")
				.queryParam("from", "2010-06-01T00:00:00Z")
				.queryParam("to", "2010-06-01T06:00:00Z")
				.queryParam("bucket", "2h")
		.when()
				.get("/api/observations/trends")
		.then()
				.statusCode(200)
				.body("sensorId", equalTo(SENSOR_ID))
				.body("variableCode", equalTo("RH"))
				.body("bucket", equalTo("2h"))
				.body("points.time", contains("2010-06-01T00:00:00Z", "2010-06-01T02:00:00Z", "2010-06-01T04:00:00Z"))
				.extract().jsonPath();

		assertThat(json.getDouble("points[0].avg")).isEqualTo(50.0);
		assertThat(json.getDouble("points[0].validRatio")).isEqualTo(0.5);
		assertThat(json.getDouble("points[1].avg")).isEqualTo(53.0);
		assertThat(json.getDouble("points[2].avg")).isEqualTo(54.5);
		assertThat(json.getDouble("points[2].min")).isEqualTo(54.0);
		assertThat(json.getDouble("points[2].max")).isEqualTo(55.0);
		assertThat(json.getDouble("points[2].validRatio")).isEqualTo(1.0);
	}

	@Test
	void invalidBucketReturns400() {
		given()
				.queryParam("sensorId", SENSOR_ID)
				.queryParam("variable", "RH")
				.queryParam("from", "2010-06-01T00:00:00Z")
				.queryParam("to", "2010-06-01T06:00:00Z")
				.queryParam("bucket", "1y")
		.when()
				.get("/api/observations/trends")
		.then()
				.statusCode(400)
				.body("status", equalTo(400));
	}

	@Test
	void returnsCompleteWindow() {
		JsonPath json = given()
				.queryParam("sensorId", SENSOR_ID)
				.queryParam("size", 2)
		.when()
				.get("/api/observations/window")
		.then()
				.statusCode(200)
				.body("dataset", equalTo("JENA_CLIMATE"))
				.body("variables", contains("T", "RH"))
				.body("timestamps", contains("2010-06-01T04:00:00Z", "2010-06-01T05:00:00Z"))
				.body("complete", equalTo(true))
				.extract().jsonPath();

		assertThat(json.getList("values[0]", Double.class)).containsExactly(14.0, 54.0);
		assertThat(json.getList("values[1]", Double.class)).containsExactly(15.0, 55.0);
		assertThat(json.getDouble("missingRatio")).isEqualTo(0.0);
	}

	@Test
	void windowWithGapsReturnsNullsAndMissingRatio() {
		JsonPath json = given()
				.queryParam("sensorId", SENSOR_ID)
				.queryParam("size", 8)
		.when()
				.get("/api/observations/window")
		.then()
				.statusCode(200)
				.body("timestamps", hasSize(8))
				.body("timestamps[0]", equalTo("2010-05-31T22:00:00Z"))
				.body("timestamps[7]", equalTo("2010-06-01T05:00:00Z"))
				.body("values", hasSize(8))
				.body("complete", equalTo(false))
				.extract().jsonPath();

		List<List<Double>> expected = List.of(
				Arrays.asList(null, null),
				Arrays.asList(null, null),
				Arrays.asList(10.0, 50.0),
				Arrays.asList(11.0, null),
				Arrays.asList(null, null),
				Arrays.asList(null, 53.0),
				Arrays.asList(14.0, 54.0),
				Arrays.asList(15.0, 55.0));
		for (int i = 0; i < expected.size(); i++) {
			assertThat(json.getList("values[" + i + "]", Double.class)).containsExactlyElementsOf(expected.get(i));
		}
		assertThat(json.getDouble("missingRatio")).isCloseTo(8.0 / 16, within(1e-9));
	}

	@Test
	void windowForUnknownSensorReturns404() {
		given()
				.queryParam("sensorId", "20000000-0000-0000-0000-0000000000ff")
				.queryParam("size", 6)
		.when()
				.get("/api/observations/window")
		.then()
				.statusCode(404);
	}

	@Test
	void windowWithoutSizeReturns400() {
		given()
				.queryParam("sensorId", SENSOR_ID)
		.when()
				.get("/api/observations/window")
		.then()
				.statusCode(400);
	}

}
