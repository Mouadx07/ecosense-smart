package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;
import ma.emsi.ecosense.observation.TestJwt;

class SecurityTest extends AbstractApiTest {

	private static final String JENA_SENSOR_ID = "20000000-0000-0000-0000-000000000001";

	@Test
	void rejectsRequestWithoutToken() {
		given().auth().none()
				.when().get("/api/sensors")
				.then()
				.statusCode(401)
				.body("status", equalTo(401))
				.body("error", equalTo("Unauthorized"))
				.body("path", equalTo("/api/sensors"));
	}

	@Test
	void rejectsTokenWithBadSignature() {
		given().auth().oauth2(TestJwt.token("ADMIN") + "x")
				.when().get("/api/sensors")
				.then()
				.statusCode(401);
	}

	@Test
	void healthIsPublic() {
		given().auth().none().when().get("/actuator/health").then().statusCode(200);
	}

	@Test
	void viewerReadsButCannotIngest() {
		given().auth().oauth2(TestJwt.token("VIEWER"))
				.when().get("/api/sensors")
				.then()
				.statusCode(200);

		given().auth().oauth2(TestJwt.token("VIEWER"))
				.contentType(ContentType.JSON)
				.body(Map.of("sensorCode", "AIRQ-01", "timestamp", "2004-03-10T18:00:00Z",
						"values", List.of(Map.of("variableCode", "CO", "value", 2.6))))
				.when().post("/api/observations")
				.then()
				.statusCode(403)
				.body("status", equalTo(403))
				.body("error", equalTo("Forbidden"));
	}

	@Test
	void windowRequiresServiceRole() {
		given().auth().oauth2(TestJwt.token("ADMIN"))
				.queryParam("sensorId", JENA_SENSOR_ID).queryParam("size", 1)
				.when().get("/api/observations/window")
				.then()
				.statusCode(403);
	}

	@Test
	void adminRoleIncludesAnalystAndViewer() {
		given().auth().oauth2(TestJwt.token("ADMIN"))
				.when().get("/api/variables")
				.then()
				.statusCode(200);
	}

	@Test
	void sensorRoleCannotRead() {
		given().auth().oauth2(TestJwt.token("SENSOR"))
				.when().get("/api/sensors")
				.then()
				.statusCode(403);
	}

}
