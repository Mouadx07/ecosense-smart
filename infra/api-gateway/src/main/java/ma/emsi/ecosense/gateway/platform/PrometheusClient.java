package ma.emsi.ecosense.gateway.platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

/**
 * Instant queries against the Prometheus HTTP API. An empty Optional means Prometheus did not answer;
 * an empty list means the query matched no series.
 */
@Component
class PrometheusClient {

	private final WebClient webClient;

	private final PlatformProperties properties;

	PrometheusClient(PlatformProperties properties) {
		this.webClient = WebClient.builder().baseUrl(properties.prometheusUrl()).build();
		this.properties = properties;
	}

	Mono<Optional<List<MetricSample>>> query(String promql) {
		return webClient.get()
				.uri(uri -> uri.path("/api/v1/query").queryParam("query", "{q}").build(promql))
				.retrieve()
				.bodyToMono(JsonNode.class)
				.map(body -> Optional.of(samples(body)))
				.timeout(properties.timeout())
				.onErrorResume(ex -> Mono.just(Optional.empty()));
	}

	private static List<MetricSample> samples(JsonNode body) {
		if (!"success".equals(body.path("status").asString())) {
			throw new IllegalStateException("Prometheus query failed");
		}
		List<MetricSample> samples = new ArrayList<>();
		for (JsonNode series : body.path("data").path("result")) {
			double value = Double.parseDouble(series.path("value").path(1).asString("NaN"));
			if (Double.isNaN(value) || Double.isInfinite(value)) {
				continue;
			}
			Map<String, String> labels = new HashMap<>();
			series.path("metric").properties().forEach(label -> labels.put(label.getKey(), label.getValue().asString()));
			samples.add(new MetricSample(labels, value));
		}
		return samples;
	}

}
