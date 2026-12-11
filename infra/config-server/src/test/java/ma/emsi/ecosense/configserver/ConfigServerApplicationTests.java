package ma.emsi.ecosense.configserver;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.hasItems;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import io.restassured.RestAssured;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.consul.enabled=false",
		"spring.cloud.config.server.git.basedir=${java.io.tmpdir}/ecosense-config-test" })
class ConfigServerApplicationTests {

	@TempDir
	static Path origin;

	@LocalServerPort
	int port;

	@DynamicPropertySource
	static void gitRepository(DynamicPropertyRegistry registry) throws IOException, GitAPIException {
		Path configDir = Files.createDirectories(origin.resolve("infra/config-repo"));
		Files.writeString(configDir.resolve("application.yml"), "shared:\n  value: from-application\n");
		Files.writeString(configDir.resolve("observation-service.yml"), "specific:\n  value: from-service\n");
		try (Git git = Git.init().setDirectory(origin.toFile()).setInitialBranch("main").call()) {
			git.add().addFilepattern(".").call();
			git.commit().setMessage("init").setSign(false).call();
		}
		registry.add("spring.cloud.config.server.git.uri", origin::toString);
	}

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
	}

	@Test
	void servesMergedPropertiesForService() {
		given()
			.when().get("/observation-service/default")
			.then()
			.statusCode(200)
			.body("name", equalTo("observation-service"))
			.body("propertySources.source", hasItems(
					hasEntry("specific.value", "from-service"),
					hasEntry("shared.value", "from-application")));
	}

	@Test
	void exposesHealth() {
		given()
			.when().get("/actuator/health")
			.then()
			.statusCode(200)
			.body("status", equalTo("UP"));
	}

}
