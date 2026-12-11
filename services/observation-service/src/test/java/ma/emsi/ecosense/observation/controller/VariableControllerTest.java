package ma.emsi.ecosense.observation.controller;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;

class VariableControllerTest extends AbstractApiTest {

	private static final String AH_ID = "30000000-0000-0000-0000-000000000012";

	@Test
	void listsSeededVariables() {
		given()
		.when()
				.get("/api/variables")
		.then()
				.statusCode(200)
				.body("$", hasSize(12))
				.body("code", hasItems("p", "T", "RH", "wv", "sh", "rho", "CO", "PT08.S1", "C6H6", "NOx", "NO2", "AH"))
				.body("find { it.code == 'wv' }.missingCode", equalTo(-9999.0f))
				.body("find { it.code == 'CO' }.missingCode", equalTo(-200.0f))
				.body("find { it.code == 'CO' }.unit", equalTo("mg/m3"));
	}

	@Test
	void updatesValidRange() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("code", "AH", "label", "Humidité absolue", "unit", "g/m3",
						"minValid", 0.1, "maxValid", 3.0, "missingCode", -200))
		.when()
				.put("/api/variables/{id}", AH_ID)
		.then()
				.statusCode(200)
				.body("id", equalTo(AH_ID))
				.body("minValid", equalTo(0.1f))
				.body("maxValid", equalTo(3.0f));
	}

	@Test
	void rejectsInvertedRange() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("code", "AH", "label", "Humidité absolue", "unit", "g/m3",
						"minValid", 5.0, "maxValid", 1.0))
		.when()
				.put("/api/variables/{id}", AH_ID)
		.then()
				.statusCode(400);
	}

	@Test
	void updateOfUnknownVariableReturns404() {
		given()
				.contentType(ContentType.JSON)
				.body(Map.of("code", "ZZ", "label", "Unknown", "unit", "-"))
		.when()
				.put("/api/variables/{id}", "00000000-0000-0000-0000-000000000000")
		.then()
				.statusCode(404);
	}

}
