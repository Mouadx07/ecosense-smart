package ma.emsi.ecosense.gateway;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.reactive.observation.DefaultServerRequestObservationConvention;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.sun.net.httpserver.HttpServer;

import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.restassured.RestAssured;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false" })
class LiveStreamObservationConventionTest {

	private static final String REQUESTS = "http.server.requests";

	private static final HttpServer SERVICE = startService();

	@LocalServerPort
	int port;

	@Autowired
	MeterRegistry registry;

	@DynamicPropertySource
	static void routedService(DynamicPropertyRegistry properties) {
		String route = "spring.cloud.gateway.server.webflux.routes[0].";
		properties.add(route + "id", () -> "environment-alert-service");
		properties.add(route + "uri", () -> "http://localhost:" + SERVICE.getAddress().getPort());
		properties.add(route + "predicates[0]", () -> "Path=/api/alerts/**,/api/activity/**");
	}

	@BeforeEach
	void setUp() {
		RestAssured.port = port;
		registry.find(REQUESTS).meters().stream().map(Meter::getId).forEach(registry::remove);
	}

	@AfterAll
	static void stop() {
		SERVICE.stop(0);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/api/alerts/stream", "/api/activity/stream" })
	void liveStreamsAreRecordedUnderTheirAddress(String stream) {
		call(stream);

		assertThat(recordedUris(1)).containsExactly(stream);
		Timer timer = registry.get(REQUESTS).tag("uri", stream).timer();
		assertThat(timer.getId().getTag("method")).isEqualTo("GET");
		assertThat(timer.getId().getTag("status")).isEqualTo("200");
		assertThat(timer.getId().getTag("outcome")).isEqualTo("SUCCESS");
	}

	@Test
	void otherRoutedRequestsStayUnknown() {
		List<String> paths = List.of("/api/alerts", "/api/alerts/42", "/api/alerts/stream/42", "/api/activity");
		paths.forEach(this::call);

		assertThat(recordedUris(paths.size())).containsExactly("UNKNOWN");
	}

	@Test
	void ownEndpointsKeepTheirLabel() {
		given().when().get("/actuator/health").then().statusCode(200);
		given().spec(TestJwt.as("VIEWER")).when().get("/api/platform/overview").then().statusCode(403);

		assertThat(recordedUris(2)).containsExactlyInAnyOrder("/actuator/health", "/api/platform/overview");
	}

	@Test
	void onlyTheUriLabelDiffersFromTheDefault() {
		ServerRequestObservationContext context = new ServerRequestObservationContext(
				MockServerHttpRequest.method(HttpMethod.GET, "/api/alerts/stream").build(),
				new MockServerHttpResponse(), Map.of());
		var custom = new LiveStreamObservationConvention();
		var standard = new DefaultServerRequestObservationConvention();

		assertThat(custom.getName()).isEqualTo(standard.getName());
		assertThat(custom.getContextualName(context)).isEqualTo(standard.getContextualName(context));
		assertThat(custom.getHighCardinalityKeyValues(context)).isEqualTo(standard.getHighCardinalityKeyValues(context));
		assertThat(custom.getLowCardinalityKeyValues(context).stream().filter(tag -> !tag.getKey().equals("uri")))
			.containsExactlyElementsOf(standard.getLowCardinalityKeyValues(context)
				.stream()
				.filter(tag -> !tag.getKey().equals("uri"))
				.toList());
		assertThat(custom.getLowCardinalityKeyValues(context)).contains(KeyValue.of("uri", "/api/alerts/stream"));
	}

	private void call(String path) {
		given().spec(TestJwt.as("VIEWER")).when().get(path).then().statusCode(200);
	}

	/** The timer is stopped just after the response is sent, so the expected number of requests is awaited. */
	private List<String> recordedUris(int requests) {
		long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
		while (registry.find(REQUESTS).timers().stream().mapToLong(Timer::count).sum() < requests
				&& System.nanoTime() < deadline) {
			Thread.onSpinWait();
		}
		return registry.find(REQUESTS)
			.timers()
			.stream()
			.map(timer -> timer.getId().getTag("uri"))
			.distinct()
			.toList();
	}

	private static HttpServer startService() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext("/api", exchange -> {
				exchange.sendResponseHeaders(200, -1);
				exchange.close();
			});
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
