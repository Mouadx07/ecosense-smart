package ma.emsi.ecosense.gateway.platform;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;

@Component
class ConsulClient {

	private final WebClient webClient;

	private final PlatformProperties properties;

	ConsulClient(PlatformProperties properties) {
		this.webClient = WebClient.builder().baseUrl(properties.consulUrl()).build();
		this.properties = properties;
	}

	/**
	 * Service name to "at least one instance has all its checks passing". Stopped containers can stay
	 * registered with a critical check, so instances are judged one by one.
	 */
	Mono<Optional<Map<String, Boolean>>> serviceHealth() {
		return webClient.get()
				.uri("/v1/health/state/any")
				.retrieve()
				.bodyToMono(JsonNode.class)
				.map(checks -> Optional.of(healthByService(checks)))
				.timeout(properties.timeout())
				.onErrorResume(ex -> Mono.just(Optional.empty()));
	}

	private static Map<String, Boolean> healthByService(JsonNode checks) {
		Map<String, String> serviceOfInstance = new HashMap<>();
		Map<String, Boolean> instancePassing = new HashMap<>();
		for (JsonNode check : checks) {
			String service = check.path("ServiceName").asString("");
			if (service.isEmpty()) {
				continue;
			}
			String instance = check.path("ServiceID").asString(service);
			serviceOfInstance.put(instance, service);
			boolean passing = "passing".equals(check.path("Status").asString());
			instancePassing.merge(instance, passing, Boolean::logicalAnd);
		}
		Map<String, Boolean> health = new HashMap<>();
		instancePassing.forEach((instance, passing) -> health.merge(serviceOfInstance.get(instance), passing,
				Boolean::logicalOr));
		return health;
	}

}
