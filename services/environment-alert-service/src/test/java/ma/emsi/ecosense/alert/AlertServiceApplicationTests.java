package ma.emsi.ecosense.alert;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import ma.emsi.ecosense.alert.repository.AlertRepository;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "spring.cloud.config.enabled=false", "spring.cloud.consul.enabled=false" })
@Testcontainers
class AlertServiceApplicationTests {

	@Container
	@ServiceConnection
	static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

	@LocalServerPort
	int port;

	@Autowired
	AlertRepository alerts;

	@Test
	void contextLoads() {
		assertThat(alerts).isNotNull();
	}

	@Test
	void unknownPathReturnsErrorResponse() {
		RestAssured.given().port(port).auth().oauth2(TestJwt.token("VIEWER"))
				.when().get("/api/v1/unknown")
				.then().statusCode(404)
				.contentType(ContentType.JSON)
				.body("status", equalTo(404))
				.body("error", equalTo("Not Found"))
				.body("path", equalTo("/api/v1/unknown"))
				.body("timestamp", notNullValue());
	}

}
