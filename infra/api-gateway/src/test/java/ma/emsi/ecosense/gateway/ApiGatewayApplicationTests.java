package ma.emsi.ecosense.gateway;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"spring.cloud.gateway.server.webflux.routes[0].id=observation-service",
		"spring.cloud.gateway.server.webflux.routes[0].uri=lb://observation-service",
		"spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/api/observations/**",
		"spring.cloud.gateway.server.webflux.globalcors.cors-configurations.[/**].allowed-origins=http://localhost:5173",
		"spring.cloud.gateway.server.webflux.globalcors.cors-configurations.[/**].allowed-methods=GET,POST" })
class ApiGatewayApplicationTests {

	@LocalServerPort
	int port;

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
	}

	@Test
	void exposesHealth() {
		given()
			.when().get("/actuator/health")
			.then()
			.statusCode(200)
			.body("status", equalTo("UP"));
	}

	@Test
	void unknownRouteReturnsNotFound() {
		given()
			.auth().oauth2(TestJwt.token("VIEWER"))
			.when().get("/api/unknown")
			.then()
			.statusCode(404);
	}

	@Test
	void routedServiceWithoutInstanceIsUnavailable() {
		given()
			.auth().oauth2(TestJwt.token("VIEWER"))
			.when().get("/api/observations")
			.then()
			.statusCode(503);
	}

	@Test
	void allowsFrontendOrigin() {
		given()
			.header("Origin", "http://localhost:5173")
			.header("Access-Control-Request-Method", "GET")
			.when().options("/api/observations")
			.then()
			.statusCode(200)
			.header("Access-Control-Allow-Origin", "http://localhost:5173");
	}

	@Test
	void rejectsRequestWithoutToken() {
		given()
			.when().get("/api/observations")
			.then()
			.statusCode(401)
			.body("status", equalTo(401))
			.body("path", equalTo("/api/observations"));
	}

	@Test
	void rejectsInvalidToken() {
		given()
			.auth().oauth2("not-a-jwt")
			.when().get("/api/observations")
			.then()
			.statusCode(401);
	}

}
