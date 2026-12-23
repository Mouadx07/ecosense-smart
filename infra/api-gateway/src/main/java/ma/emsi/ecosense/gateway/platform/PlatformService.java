package ma.emsi.ecosense.gateway.platform;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import ma.emsi.ecosense.gateway.LiveStreamObservationConvention;
import ma.emsi.ecosense.gateway.platform.dto.ComponentStatus;
import ma.emsi.ecosense.gateway.platform.dto.ComponentStatus.Kind;
import ma.emsi.ecosense.gateway.platform.dto.ComponentStatus.Status;
import ma.emsi.ecosense.gateway.platform.dto.KafkaTopicFlow;
import ma.emsi.ecosense.gateway.platform.dto.PlatformOverview;
import ma.emsi.ecosense.gateway.platform.dto.Resilience;
import ma.emsi.ecosense.gateway.platform.dto.Resilience.BreakerState;
import ma.emsi.ecosense.gateway.platform.dto.TraceSummary;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
public class PlatformService {

	static final List<String> TOPICS = List.of("observation.ingested", "prediction.created", "alert.raised");

	private static final String GATEWAY = "api-gateway";

	private static final String INFERENCE = "ai-inference";

	private static final List<String> REGISTERED_SERVICES = List.of("observation-service", "prediction-service",
			"environment-alert-service", INFERENCE, "config-server");

	private static final String HTTP_P95 = "httpP95";

	private static final String HTTP_TRAFFIC = "httpTraffic";

	private static final String INFERENCE_P95 = "inferenceP95";

	private static final String INFERENCE_TRAFFIC = "inferenceTraffic";

	private static final String TOPIC_RATE = "topicRate";

	private static final String TOPIC_LAG = "topicLag";

	private static final String DEAD_LETTERS = "deadLetters";

	private static final String CONSUMERS = "consumers";

	private static final String BREAKER = "breaker";

	private static final String DUPLICATES = "duplicates";

	private static final String BUSINESS_HTTP = "{uri!~\"/actuator.*\"}";

	// a live connection stays open for its whole lifetime and would read as a request of 30 s
	private static final String ANSWERED_HTTP = "{uri!~\"/actuator.*|"
			+ LiveStreamObservationConvention.ALERTS_STREAM + "|" + LiveStreamObservationConvention.ACTIVITY_STREAM
			+ "\"}";

	static final Map<String, String> QUERIES = Map.of(
			HTTP_P95, "histogram_quantile(0.95, sum by (le, service) (rate(http_server_requests_seconds_bucket"
					+ ANSWERED_HTTP + "[5m])))",
			HTTP_TRAFFIC, "sum by (service) (increase(http_server_requests_seconds_count" + BUSINESS_HTTP + "[1m]))",
			INFERENCE_P95, "histogram_quantile(0.95, sum by (le) (rate(ecosense_inference_latency_seconds_bucket[5m])))",
			INFERENCE_TRAFFIC, "sum(increase(ecosense_inference_latency_seconds_count[1m]))",
			TOPIC_RATE, "sum by (topic) (rate(kafka_producer_topic_record_send_total[5m])) * 60",
			TOPIC_LAG, "sum by (topic) (kafka_consumer_fetch_manager_records_lag)",
			DEAD_LETTERS, "sum by (topic) (kafka_producer_topic_record_send_total{topic=~\".+\\\\.DLT\"})",
			CONSUMERS, "count by (messaging_source_name, application) (spring_kafka_listener_seconds_count)",
			BREAKER, "max by (state) (resilience4j_circuitbreaker_state{name=\"ai-inference\"})",
			DUPLICATES, "sum(ecosense_kafka_duplicates_total)");

	private static final int TRACE_CANDIDATES = 10;

	private final PrometheusClient prometheus;

	private final ConsulClient consul;

	private final ZipkinClient zipkin;

	private final PlatformProperties properties;

	private final WebClient webClient = WebClient.builder().build();

	public PlatformService(PrometheusClient prometheus, ConsulClient consul, ZipkinClient zipkin,
			PlatformProperties properties) {
		this.prometheus = prometheus;
		this.consul = consul;
		this.zipkin = zipkin;
		this.properties = properties;
	}

	public Mono<PlatformOverview> overview() {
		Mono<Map<String, Optional<List<MetricSample>>>> metrics = Flux.fromIterable(QUERIES.entrySet())
				.flatMap(query -> prometheus.query(query.getValue()).map(result -> Map.entry(query.getKey(), result)))
				.collectMap(Map.Entry::getKey, Map.Entry::getValue);
		return Mono.zip(metrics, consul.serviceHealth(), kafkaReachable(), keycloakReachable())
				.map(sources -> build(new Metrics(sources.getT1()), sources.getT2(), sources.getT3(),
						sources.getT4()));
	}

	public Mono<TraceSummary> latestTrace() {
		return zipkin.inferenceTraces(TRACE_CANDIDATES)
				.flatMap(traces -> Mono.justOrEmpty(TraceFlattener.latestInferenceTrace(traces)))
				.onErrorResume(ex -> Mono.empty())
				.switchIfEmpty(Mono.error(new TraceNotFoundException()));
	}

	private PlatformOverview build(Metrics metrics, Optional<Map<String, Boolean>> consulHealth,
			boolean kafkaUp, boolean keycloakUp) {
		List<KafkaTopicFlow> topics = TOPICS.stream().map(topic -> topicFlow(metrics, topic)).toList();

		Map<String, Double> p95 = metrics.byLabel(HTTP_P95, "service");
		Map<String, Double> traffic = metrics.byLabel(HTTP_TRAFFIC, "service");
		List<ComponentStatus> components = new ArrayList<>();
		components.add(service(GATEWAY, Kind.GATEWAY, 8080, null, Status.UP, metrics, p95, traffic));
		components.add(service("observation-service", Kind.SERVICE, 8081, "PostgreSQL + TimescaleDB",
				status(consulHealth, "observation-service"), metrics, p95, traffic));
		components.add(service("prediction-service", Kind.SERVICE, 8082, "PostgreSQL",
				status(consulHealth, "prediction-service"), metrics, p95, traffic));
		components.add(service("environment-alert-service", Kind.SERVICE, 8083, "MongoDB",
				status(consulHealth, "environment-alert-service"), metrics, p95, traffic));
		components.add(inference(status(consulHealth, INFERENCE), metrics));
		components.add(kafka(kafkaUp, metrics, topics));
		components.add(new ComponentStatus("keycloak", Kind.INFRASTRUCTURE, 8180, null,
				keycloakUp ? Status.UP : Status.DOWN, null, null, null));
		components.add(consulComponent(consulHealth));
		components.add(new ComponentStatus("config-server", Kind.INFRASTRUCTURE, 8888, "config-repo (git)",
				status(consulHealth, "config-server"), null, null, null));

		Resilience resilience = new Resilience(breaker(metrics), metrics.single(DUPLICATES)
				.map(Math::round)
				.orElse(null));
		return new PlatformOverview(Instant.now(), components, topics, resilience);
	}

	private static ComponentStatus service(String name, Kind kind, int port, String store, Status status,
			Metrics metrics, Map<String, Double> p95, Map<String, Double> traffic) {
		Double latency = p95.get(name);
		return new ComponentStatus(name, kind, port, store, status, "p95", latency == null ? null : ms(latency),
				metrics.answered(HTTP_TRAFFIC) ? traffic.getOrDefault(name, 0.0) > 0 : null);
	}

	private static ComponentStatus inference(Status status, Metrics metrics) {
		String latency = metrics.single(INFERENCE_P95).map(PlatformService::ms).orElse(null);
		Boolean traffic = metrics.answered(INFERENCE_TRAFFIC)
				? metrics.single(INFERENCE_TRAFFIC).orElse(0.0) > 0
				: null;
		return new ComponentStatus(INFERENCE, Kind.INFERENCE, 8000, "modèles V3.1.1", status, "p95", latency,
				traffic);
	}

	private static ComponentStatus kafka(boolean up, Metrics metrics, List<KafkaTopicFlow> topics) {
		List<Double> rates = topics.stream()
				.map(KafkaTopicFlow::messagesPerMinute)
				.filter(rate -> rate != null)
				.toList();
		Double total = rates.isEmpty() ? null : rates.stream().mapToDouble(Double::doubleValue).sum();
		return new ComponentStatus("kafka", Kind.BROKER, 9092, null, up ? Status.UP : Status.DOWN, "débit",
				total == null ? null : String.format(Locale.ROOT, "%.1f msg/min", total),
				metrics.answered(TOPIC_RATE) ? total != null && total > 0 : null);
	}

	private static ComponentStatus consulComponent(Optional<Map<String, Boolean>> health) {
		String registered = health.map(services -> services.values().stream().filter(Boolean::booleanValue).count())
				.map(count -> count + " en service")
				.orElse(null);
		return new ComponentStatus("consul", Kind.INFRASTRUCTURE, 8500, null,
				health.isPresent() ? Status.UP : Status.DOWN, registered == null ? null : "services", registered,
				null);
	}

	private static KafkaTopicFlow topicFlow(Metrics metrics, String topic) {
		Double rate = metrics.byLabel(TOPIC_RATE, "topic").get(topic);
		Double lag = metrics.byLabel(TOPIC_LAG, "topic").get(topic);
		// no DLT series means nothing was ever dead-lettered, as long as Prometheus answered
		Long deadLetters = metrics.answered(DEAD_LETTERS)
				? Math.round(metrics.byLabel(DEAD_LETTERS, "topic").getOrDefault(topic + ".DLT", 0.0))
				: null;
		List<String> consumers = metrics.samples(CONSUMERS)
				.stream()
				.filter(sample -> topic.equals(sample.label("messaging_source_name")))
				.map(sample -> sample.label("application"))
				.filter(application -> application != null)
				.distinct()
				.sorted()
				.toList();
		return new KafkaTopicFlow(topic, rate == null ? null : round(rate), lag == null ? null : Math.round(lag),
				deadLetters, consumers);
	}

	private static BreakerState breaker(Metrics metrics) {
		return metrics.samples(BREAKER)
				.stream()
				.filter(sample -> sample.value() >= 1)
				.map(sample -> switch (String.valueOf(sample.label("state"))) {
					case "closed" -> BreakerState.CLOSED;
					case "open", "forced_open" -> BreakerState.OPEN;
					case "half_open" -> BreakerState.HALF_OPEN;
					default -> BreakerState.UNKNOWN;
				})
				.findFirst()
				.orElse(BreakerState.UNKNOWN);
	}

	private static Status status(Optional<Map<String, Boolean>> health, String service) {
		return health.map(services -> Boolean.TRUE.equals(services.get(service)) ? Status.UP : Status.DOWN)
				.orElse(Status.UNKNOWN);
	}

	private Mono<Boolean> kafkaReachable() {
		String broker = properties.kafkaBootstrap().split(",")[0].trim();
		int colon = broker.lastIndexOf(':');
		String host = broker.substring(0, colon);
		int port = Integer.parseInt(broker.substring(colon + 1));
		int timeoutMs = (int) properties.timeout().toMillis();
		return Mono.fromCallable(() -> {
			try (Socket socket = new Socket()) {
				socket.connect(new InetSocketAddress(host, port), timeoutMs);
				return true;
			}
		}).subscribeOn(Schedulers.boundedElastic()).timeout(properties.timeout()).onErrorReturn(false);
	}

	private Mono<Boolean> keycloakReachable() {
		return webClient.get()
				.uri(properties.keycloakUrl() + "/realms/{realm}/.well-known/openid-configuration", properties.realm())
				.retrieve()
				.toBodilessEntity()
				.map(response -> true)
				.timeout(properties.timeout())
				.onErrorReturn(false);
	}

	private static String ms(double seconds) {
		return String.format(Locale.ROOT, "%.0f ms", seconds * 1000);
	}

	private static double round(double value) {
		return Math.round(value * 10) / 10.0;
	}

	private record Metrics(Map<String, Optional<List<MetricSample>>> results) {

		boolean answered(String key) {
			return results.getOrDefault(key, Optional.empty()).isPresent();
		}

		List<MetricSample> samples(String key) {
			return results.getOrDefault(key, Optional.empty()).orElse(List.of());
		}

		Optional<Double> single(String key) {
			return samples(key).stream().map(MetricSample::value).findFirst();
		}

		Map<String, Double> byLabel(String key, String label) {
			return samples(key).stream()
					.filter(sample -> sample.label(label) != null)
					.collect(Collectors.toMap(sample -> sample.label(label), MetricSample::value, Double::sum));
		}

	}

}
