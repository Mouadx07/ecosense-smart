package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;

class SensorControllerTest extends AbstractApiTest {

	@Test
	void listsSeededSensorsWithVariablesInModelOrder() {
		given()
		.when()
				.get("/api/sensors")
		.then()
				.statusCode(200)
				.body("find { it.code == 'JENA-01' }.stationId", equalTo(JENA_STATION_ID))
				.body("find { it.code == 'JENA-01' }.variableCodes", contains("p", "T", "RH", "wv", "sh", "rho"))
				.body("find { it.code == 'AIRQ-01' }.variableCodes",
						contains("CO", "PT08.S1", "C6H6", "NOx", "NO2", "T", "RH", "AH"));
	}

	@Test
	void createsSensor() {
		given()
				.contentType(ContentType.JSON)
				.body(sensor("JENA-02", List.of("T", "p")))
		.when()
				.post("/api/sensors")
		.then()
				.statusCode(201)
				.body("id", notNullValue())
				.body("code", equalTo("JENA-02"))
				.body("status", equalTo("ACTIVE"))
				.body("variableCodes", contains("T", "p"));
	}

	@Test
	void rejectsDuplicateSensorCode() {
		given()
				.contentType(ContentType.JSON)
				.body(sensor("JENA-01", List.of("T")))
		.when()
				.post("/api/sensors")
		.then()
				.statusCode(409)
				.body("status", equalTo(409))
				.body("path", equalTo("/api/sensors"));
	}

	@Test
	void rejectsInvalidSensor() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("code", "JENA-03"))
		.when()
				.post("/api/sensors")
		.then()
				.statusCode(400)
				.body("error", equalTo("Bad Request"))
				.body("message", notNullValue());
	}

	@Test
	void rejectsUnknownVariable() {
		given()
				.contentType(ContentType.JSON)
				.body(sensor("JENA-04", List.of("T", "XYZ")))
		.when()
				.post("/api/sensors")
		.then()
				.statusCode(400);
	}

	@Test
	void updatesSensorAndReordersVariables() {
		String id = given()
				.contentType(ContentType.JSON)
				.body(sensor("JENA-05", List.of("p", "T", "RH")))
				.post("/api/sensors")
				.then().statusCode(201)
				.extract().path("id");

		Map<String, Object> changed = sensor("JENA-05", List.of("RH", "p", "wv"));
		changed.put("name", "Renamed");
		changed.put("status", "MAINTENANCE");

		given()
				.contentType(ContentType.JSON)
				.body(changed)
		.when()
				.put("/api/sensors/{id}", id)
		.then()
				.statusCode(200)
				.body("id", equalTo(id))
				.body("name", equalTo("Renamed"))
				.body("status", equalTo("MAINTENANCE"))
				.body("variableCodes", contains("RH", "p", "wv"));

		given()
				.get("/api/sensors")
		.then()
				.body("find { it.code == 'JENA-05' }.variableCodes", contains("RH", "p", "wv"));
	}

	@Test
	void updateOfUnknownSensorReturns404() {
		given()
				.contentType(ContentType.JSON)
				.body(sensor("JENA-06", List.of("T")))
		.when()
				.put("/api/sensors/{id}", "00000000-0000-0000-0000-000000000000")
		.then()
				.statusCode(404)
				.body("status", equalTo(404));
	}

	private static Map<String, Object> sensor(String code, List<String> variableCodes) {
		return new HashMap<>(Map.of(
				"stationId", JENA_STATION_ID,
				"code", code,
				"name", "Sensor " + code,
				"status", "ACTIVE",
				"variableCodes", variableCodes));
	}

}
