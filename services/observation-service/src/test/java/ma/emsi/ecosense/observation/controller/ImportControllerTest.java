package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;

class ImportControllerTest extends AbstractApiTest {

	private static final String AIRQ_STATION_ID = "10000000-0000-0000-0000-000000000002";

	@Test
	void importsHourlyRowsOfJenaCsv() throws Exception {
		String sensorId = createSensor("JENA-IMP", JENA_STATION_ID, List.of("p", "T", "RH", "wv", "sh", "rho"));

		JsonPath job = waitUntilFinished(submit("JENA-IMP", "jena_climate_sample.csv"));

		assertThat(job.getString("status"), equalTo("DONE"));
		assertThat(job.getInt("totalRows"), equalTo(8));
		assertThat(job.getInt("acceptedRows"), equalTo(8));

		given()
				.queryParam("sensorId", sensorId)
				.queryParam("variable", "T")
		.when()
				.get("/api/observations")
		.then()
				.statusCode(200)
				.body("$", hasSize(8))
				.body("time", everyItem(endsWith(":00:00Z")))
				.body("find { it.time == '2009-01-01T01:00:00Z' }.value", equalTo(-8.05f));
	}

	@Test
	void importsAirQualityCsvAndSkipsMissingValues() throws Exception {
		String sensorId = createSensor("AIRQ-IMP", AIRQ_STATION_ID,
				List.of("CO", "PT08.S1", "C6H6", "NOx", "NO2", "T", "RH", "AH"));

		JsonPath job = waitUntilFinished(submit("AIRQ-IMP", "air_quality_sample.csv"));

		assertThat(job.getString("status"), equalTo("DONE"));
		assertThat(job.getInt("totalRows"), equalTo(50));
		assertThat(job.getInt("acceptedRows"), equalTo(50));

		given()
				.queryParam("sensorId", sensorId)
				.queryParam("variable", "CO")
		.when()
				.get("/api/observations")
		.then()
				.statusCode(200)
				.body("$", hasSize(47))
				.body("time", not(hasItem("2004-03-11T04:00:00Z")))
				.body("find { it.time == '2004-03-10T18:00:00Z' }.value", equalTo(2.6f));

		given()
				.queryParam("sensorId", sensorId)
				.queryParam("variable", "T")
		.when()
				.get("/api/observations")
		.then()
				.statusCode(200)
				.body("find { it.time == '2004-03-11T04:00:00Z' }.value", equalTo(10.1f));
	}

	@Test
	void rejectsUnknownSensor() throws IOException {
		given()
				.multiPart("file", "sample.csv", resource("jena_climate_sample.csv"), "text/csv")
				.multiPart("sensorCode", "NOPE")
		.when()
				.post("/api/data/import")
		.then()
				.statusCode(400)
				.body("status", equalTo(400))
				.body("path", equalTo("/api/data/import"));
	}

	@Test
	void rejectsMissingFile() {
		given()
				.multiPart("sensorCode", "JENA-01")
		.when()
				.post("/api/data/import")
		.then()
				.statusCode(400)
				.body("status", equalTo(400));
	}

	@Test
	void returns404ForUnknownJob() {
		given()
		.when()
				.get("/api/data/import/{id}", "00000000-0000-0000-0000-000000000000")
		.then()
				.statusCode(404)
				.body("status", equalTo(404));
	}

	private String submit(String sensorCode, String sample) throws IOException {
		return given()
				.multiPart("file", sample, resource(sample), "text/csv")
				.multiPart("sensorCode", sensorCode)
		.when()
				.post("/api/data/import")
		.then()
				.statusCode(202)
				.body("id", notNullValue())
				.body("fileName", equalTo(sample))
				.body("status", equalTo("PENDING"))
				.body("totalRows", equalTo(0))
				.extract().path("id");
	}

	private JsonPath waitUntilFinished(String jobId) throws InterruptedException {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
		while (true) {
			JsonPath job = given()
					.get("/api/data/import/{id}", jobId)
			.then()
					.statusCode(200)
					.extract().jsonPath();
			String status = job.getString("status");
			if ("DONE".equals(status) || "FAILED".equals(status) || Instant.now().isAfter(deadline)) {
				return job;
			}
			Thread.sleep(200);
		}
	}

	private String createSensor(String code, String stationId, List<String> variableCodes) {
		return given()
				.contentType(ContentType.JSON)
				.body(Map.of("stationId", stationId, "code", code, "name", code, "status", "ACTIVE",
						"variableCodes", variableCodes))
		.when()
				.post("/api/sensors")
		.then()
				.statusCode(201)
				.extract().path("id");
	}

	private static byte[] resource(String name) throws IOException {
		try (InputStream in = ImportControllerTest.class.getResourceAsStream("/import/" + name)) {
			return in.readAllBytes();
		}
	}

}
