package ma.emsi.ecosense.gateway.platform;

import java.time.Duration;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

@Component
class ZipkinClient {

	private static final long LOOKBACK_MS = Duration.ofDays(1).toMillis();

	private final WebClient webClient;

	private final PlatformProperties properties;

	ZipkinClient(PlatformProperties properties) {
		this.webClient = WebClient.builder().baseUrl(properties.zipkinUrl()).build();
		this.properties = properties;
	}

	/** Recent prediction-service traces that contain a call to the inference endpoint. */
	Mono<JsonNode> inferenceTraces(int limit) {
		return webClient.get()
				.uri(uri -> uri.path("/api/v2/traces")
						.queryParam("serviceName", "prediction-service")
						.queryParam("annotationQuery", "{q}")
						.queryParam("limit", limit)
						.queryParam("lookback", LOOKBACK_MS)
						.build("http.url=/predict"))
				.retrieve()
				.bodyToMono(JsonNode.class)
				.timeout(properties.timeout());
	}

}
