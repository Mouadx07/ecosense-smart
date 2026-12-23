package ma.emsi.ecosense.gateway.platform;

import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import io.restassured.RestAssured;
import ma.emsi.ecosense.gateway.TestJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"ecosense.platform.timeout=1s" })
class PlatformControllerTest {

	private static final Set<String> DOWN = ConcurrentHashMap.newKeySet();

	private static final HttpServer STUB = startStub();

	private static final ServerSocket KAFKA = openKafka();

	@LocalServerPort
	int port;

	@DynamicPropertySource
	static void platformUrls(DynamicPropertyRegistry registry) {
		String base = "http://localhost:" + STUB.getAddress().getPort();
		registry.add("ecosense.platform.consul-url", () -> base + "/consul");
		registry.add("ecosense.platform.prometheus-url", () -> base + "/prometheus");
		registry.add("ecosense.platform.zipkin-url", () -> base + "/zipkin");
		registry.add("ecosense.platform.keycloak-url", () -> base + "/keycloak");
		registry.add("ecosense.platform.kafka-bootstrap", () -> "localhost:" + KAFKA.getLocalPort());
	}

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		DOWN.clear();
	}

	@AfterAll
	static void stop() throws IOException {
		STUB.stop(0);
		KAFKA.close();
	}

	@Test
	void overviewGathersAllSources() {
		given().spec(TestJwt.as("ADMIN"))
			.when().get("/api/platform/overview")
			.then()
			.statusCode(200)
			.body("generatedAt", notNullValue())
			.body("components", hasSize(9))
			.body("components.name", contains("api-gateway", "observation-service", "prediction-service",
					"environment-alert-service", "ai-inference", "kafka", "keycloak", "consul", "config-server"))
			.body("components.find { it.name == 'prediction-service' }.status", equalTo("UP"))
			.body("components.find { it.name == 'prediction-service' }.metricLabel", equalTo("p95"))
			.body("components.find { it.name == 'prediction-service' }.metricValue", equalTo("42 ms"))
			.body("components.find { it.name == 'prediction-service' }.trafficLastMinute", equalTo(true))
			.body("components.find { it.name == 'observation-service' }.metricValue", nullValue())
			.body("components.find { it.name == 'observation-service' }.trafficLastMinute", equalTo(false))
			.body("components.find { it.name == 'ai-inference' }.status", equalTo("DOWN"))
			.body("components.find { it.name == 'ai-inference' }.metricValue", equalTo("180 ms"))
			.body("components.find { it.name == 'kafka' }.status", equalTo("UP"))
			.body("components.find { it.name == 'kafka' }.metricValue", equalTo("15.0 msg/min"))
			.body("components.find { it.name == 'keycloak' }.status", equalTo("UP"))
			.body("components.find { it.name == 'consul' }.status", equalTo("UP"))
			.body("components.find { it.name == 'config-server' }.status", equalTo("UP"))
			.body("kafkaTopics.topic", contains("observation.ingested", "prediction.created", "alert.raised"))
			.body("kafkaTopics[0].messagesPerMinute", equalTo(12.0f))
			.body("kafkaTopics[0].lag", equalTo(4))
			.body("kafkaTopics[0].deadLetters", equalTo(2))
			.body("kafkaTopics[0].consumers", contains("environment-alert-service", "prediction-service"))
			.body("kafkaTopics[1].deadLetters", equalTo(0))
			.body("kafkaTopics[2].messagesPerMinute", nullValue())
			.body("kafkaTopics[2].consumers", empty())
			.body("resilience.aiInferenceBreaker", equalTo("OPEN"))
			.body("resilience.duplicatesIgnored", equalTo(3));
	}

	@Test
	void liveConnectionsAreLeftOutOfTheLatencyOnly() {
		Pattern latencyExclusion = excludedUris("httpP95");
		Pattern trafficExclusion = excludedUris("httpTraffic");

		for (String stream : List.of("/api/alerts/stream", "/api/activity/stream")) {
			assertThat(latencyExclusion.matcher(stream).matches(), is(true));
			assertThat(trafficExclusion.matcher(stream).matches(), is(false));
		}
		for (String uri : List.of("/api/alerts", "/api/alerts/{id}", "UNKNOWN")) {
			assertThat(latencyExclusion.matcher(uri).matches(), is(false));
		}
		assertThat(latencyExclusion.matcher("/actuator/health").matches(), is(true));
	}

	private static Pattern excludedUris(String query) {
		Matcher selector = Pattern.compile("uri!~\"([^\"]+)\"").matcher(PlatformService.QUERIES.get(query));
		assertThat(selector.find(), is(true));
		return Pattern.compile(selector.group(1));
	}

	@Test
	void prometheusDownGivesNullMetricsAndStillAnswers() {
		DOWN.add("prometheus");

		given().spec(TestJwt.as("ADMIN"))
			.when().get("/api/platform/overview")
			.then()
			.statusCode(200)
			.body("components", hasSize(9))
			.body("components.find { it.name == 'prediction-service' }.status", equalTo("UP"))
			.body("components.findAll { it.name != 'consul' }.metricValue", everyItem(nullValue()))
			.body("components.find { it.name == 'consul' }.metricValue", equalTo("5 en service"))
			.body("components.trafficLastMinute", everyItem(nullValue()))
			.body("kafkaTopics.messagesPerMinute", everyItem(nullValue()))
			.body("kafkaTopics.deadLetters", everyItem(nullValue()))
			.body("resilience.aiInferenceBreaker", equalTo("UNKNOWN"))
			.body("resilience.duplicatesIgnored", nullValue());
	}

	@Test
	void consulSlowGivesUnknownStatusesAndStillAnswers() {
		DOWN.add("consul-slow");

		given().spec(TestJwt.as("ADMIN"))
			.when().get("/api/platform/overview")
			.then()
			.statusCode(200)
			.body("components.find { it.name == 'api-gateway' }.status", equalTo("UP"))
			.body("components.find { it.name == 'prediction-service' }.status", equalTo("UNKNOWN"))
			.body("components.find { it.name == 'config-server' }.status", equalTo("UNKNOWN"))
			.body("components.find { it.name == 'consul' }.status", equalTo("DOWN"))
			.body("components.find { it.name == 'kafka' }.status", equalTo("UP"))
			.body("components.find { it.name == 'prediction-service' }.metricValue", equalTo("42 ms"));
	}

	@Test
	void keycloakDownIsReported() {
		DOWN.add("keycloak");

		given().spec(TestJwt.as("ADMIN"))
			.when().get("/api/platform/overview")
			.then()
			.statusCode(200)
			.body("components.find { it.name == 'keycloak' }.status", equalTo("DOWN"));
	}

	@Test
	void latestTraceIsFlattenedWithDepth() {
		given().spec(TestJwt.as("ADMIN"))
			.when().get("/api/platform/traces/latest")
			.then()
			.statusCode(200)
			.body("traceId", equalTo("4f1a9e000000c92b"))
			.body("durationMs", equalTo(40.0f))
			.body("spans", hasSize(8))
			.body("spans.service", contains("prediction-service", "prediction-service", "observation-service",
					"observation-service", "ai-inference", "prediction-service", "environment-alert-service",
					"environment-alert-service"))
			.body("spans.kind", contains("HTTP", "HTTP", "HTTP", "DB", "INFERENCE", "KAFKA", "KAFKA", "RULE"))
			.body("spans.depth", contains(0, 1, 2, 3, 1, 1, 2, 3))
			.body("spans[1].operation", equalTo("GET /window"))
			.body("spans[2].operation", equalTo("GET /api/observations/window"))
			.body("spans[4].operation", equalTo("POST /predict"))
			.body("spans[4].startMs", equalTo(10.0f))
			.body("spans[4].durationMs", equalTo(20.0f));
	}

	@Test
	void latestTraceWithZipkinDownIsNotFound() {
		DOWN.add("zipkin");

		given().spec(TestJwt.as("ADMIN"))
			.when().get("/api/platform/traces/latest")
			.then()
			.statusCode(404)
			.body("status", equalTo(404))
			.body("path", equalTo("/api/platform/traces/latest"));
	}

	@Test
	void viewerAndAnalystAreForbidden() {
		for (String role : new String[] { "VIEWER", "ANALYST" }) {
			given().spec(TestJwt.as(role))
				.when().get("/api/platform/overview")
				.then()
				.statusCode(403)
				.body("status", equalTo(403))
				.body("path", equalTo("/api/platform/overview"));
			given().spec(TestJwt.as(role))
				.when().get("/api/platform/traces/latest")
				.then()
				.statusCode(403);
		}
	}

	@Test
	void anonymousIsUnauthorized() {
		given()
			.when().get("/api/platform/overview")
			.then()
			.statusCode(401);
	}

	private static final String CONSUL_CHECKS = """
			[
			  {"ServiceName": "", "ServiceID": "", "Status": "passing"},
			  {"ServiceName": "observation-service", "ServiceID": "observation-service-1", "Status": "passing"},
			  {"ServiceName": "prediction-service", "ServiceID": "prediction-service-old", "Status": "critical"},
			  {"ServiceName": "prediction-service", "ServiceID": "prediction-service-2", "Status": "passing"},
			  {"ServiceName": "environment-alert-service", "ServiceID": "alert-1", "Status": "passing"},
			  {"ServiceName": "ai-inference", "ServiceID": "ai-inference-8000", "Status": "critical"},
			  {"ServiceName": "config-server", "ServiceID": "config-server-8888", "Status": "passing"},
			  {"ServiceName": "api-gateway", "ServiceID": "api-gateway-1", "Status": "passing"}
			]
			""";

	private static Map<String, String> prometheusResults() {
		Map<String, String> results = new HashMap<>();
		results.put("httpP95", """
				[{"metric": {"service": "prediction-service"}, "value": [1, "0.042"]},
				 {"metric": {"service": "observation-service"}, "value": [1, "NaN"]}]""");
		results.put("httpTraffic", """
				[{"metric": {"service": "prediction-service"}, "value": [1, "6"]},
				 {"metric": {"service": "observation-service"}, "value": [1, "0"]}]""");
		results.put("inferenceP95", "[{\"metric\": {}, \"value\": [1, \"0.18\"]}]");
		results.put("inferenceTraffic", "[{\"metric\": {}, \"value\": [1, \"0\"]}]");
		results.put("topicRate", """
				[{"metric": {"topic": "observation.ingested"}, "value": [1, "12"]},
				 {"metric": {"topic": "prediction.created"}, "value": [1, "3"]}]""");
		results.put("topicLag", """
				[{"metric": {"topic": "observation.ingested"}, "value": [1, "4"]},
				 {"metric": {"topic": "observation_ingested"}, "value": [1, "4"]}]""");
		results.put("deadLetters", "[{\"metric\": {\"topic\": \"observation.ingested.DLT\"}, \"value\": [1, \"2\"]}]");
		results.put("consumers", """
				[{"metric": {"messaging_source_name": "observation.ingested", "application": "prediction-service"},
				  "value": [1, "1"]},
				 {"metric": {"messaging_source_name": "observation.ingested",
				  "application": "environment-alert-service"}, "value": [1, "1"]},
				 {"metric": {"messaging_source_name": "prediction.created",
				  "application": "environment-alert-service"}, "value": [1, "1"]}]""");
		results.put("breaker", """
				[{"metric": {"state": "closed"}, "value": [1, "0"]},
				 {"metric": {"state": "open"}, "value": [1, "1"]}]""");
		results.put("duplicates", "[{\"metric\": {}, \"value\": [1, \"3\"]}]");
		return results;
	}

	private static HttpServer startStub() {
		try {
			Map<String, String> byQuery = new HashMap<>();
			prometheusResults().forEach((key, result) -> byQuery.put(PlatformService.QUERIES.get(key), result));
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext("/consul/v1/health/state/any", exchange -> {
				if (DOWN.contains("consul-slow")) {
					sleep(3000);
				}
				respond(exchange, 200, CONSUL_CHECKS);
			});
			server.createContext("/prometheus/api/v1/query", exchange -> {
				if (DOWN.contains("prometheus")) {
					respond(exchange, 503, "unavailable");
					return;
				}
				String query = URLDecoder.decode(exchange.getRequestURI().getRawQuery().substring("query=".length()),
						StandardCharsets.UTF_8);
				String result = byQuery.getOrDefault(query, "[]");
				respond(exchange, 200,
						"{\"status\": \"success\", \"data\": {\"resultType\": \"vector\", \"result\": " + result + "}}");
			});
			server.createContext("/zipkin/api/v2/traces", exchange -> {
				if (DOWN.contains("zipkin")) {
					respond(exchange, 500, "error");
					return;
				}
				try (InputStream traces = PlatformControllerTest.class
						.getResourceAsStream("/platform/zipkin-traces.json")) {
					respond(exchange, 200, new String(traces.readAllBytes(), StandardCharsets.UTF_8));
				}
			});
			server.createContext("/keycloak/realms/ecosense/.well-known/openid-configuration",
					exchange -> respond(exchange, DOWN.contains("keycloak") ? 503 : 200, "{}"));
			server.setExecutor(Executors.newCachedThreadPool());
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static ServerSocket openKafka() {
		try {
			return new ServerSocket(0);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

}
