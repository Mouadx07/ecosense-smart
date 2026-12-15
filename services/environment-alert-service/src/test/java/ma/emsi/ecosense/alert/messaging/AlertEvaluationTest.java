package ma.emsi.ecosense.alert.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;

import io.micrometer.core.instrument.MeterRegistry;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.document.Comparator;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;
import ma.emsi.ecosense.alert.document.StatusChange;
import ma.emsi.ecosense.alert.dto.ActivityEvent;
import ma.emsi.ecosense.alert.dto.ActivityEvent.Type;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent.MeasurementValue;
import ma.emsi.ecosense.alert.event.PredictionCreatedEvent;
import ma.emsi.ecosense.alert.event.PredictionCreatedEvent.PredictedValue;
import ma.emsi.ecosense.alert.repository.AlertRepository;
import ma.emsi.ecosense.alert.repository.AlertRuleRepository;
import ma.emsi.ecosense.alert.repository.ForecastSnapshotRepository;
import ma.emsi.ecosense.alert.repository.ProcessedEventRepository;
import ma.emsi.ecosense.alert.repository.ResidualPointRepository;
import ma.emsi.ecosense.alert.service.ActivityService;

@SpringBootTest(properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
@ActiveProfiles("test")
class AlertEvaluationTest {

	private static final String PREDICTIONS = "prediction.created";
	private static final String OBSERVATIONS = "observation.ingested";
	private static final String ALERTS = "alert.raised";
	private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

	@ServiceConnection
	static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

	@ServiceConnection
	static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

	static {
		MONGO.start();
		KAFKA.start();
		try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
			admin.createTopics(List.of(new NewTopic(PREDICTIONS, 1, (short) 1),
					new NewTopic(OBSERVATIONS, 1, (short) 1), new NewTopic(ALERTS, 1, (short) 1))).all().get();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	@Autowired
	KafkaTemplate<String, Object> kafka;

	@Autowired
	AlertRuleRepository rules;

	@Autowired
	AlertRepository alerts;

	@Autowired
	ForecastSnapshotRepository snapshots;

	@Autowired
	ResidualPointRepository residuals;

	@Autowired
	ProcessedEventRepository processedEvents;

	@Autowired
	MeterRegistry meterRegistry;

	@Autowired
	ActivityService activity;

	@Test
	void forecastAboveThresholdRaisesOneAlertAndDuplicateIsIgnored() {
		UUID sensorId = UUID.randomUUID();
		rules.save(threshold(sensorId));
		PredictionCreatedEvent event = prediction(sensorId, 2.0, 4.6, 0.1, 0.4);

		send(PREDICTIONS, event);
		awaitTrue(() -> alertsOf(sensorId).size() == 1);
		double duplicatesBefore = duplicates("prediction.created");

		send(PREDICTIONS, event);
		PredictionCreatedEvent marker = prediction(sensorId, 1.0, 1.0, 0.1, 0.4);
		send(PREDICTIONS, marker);
		awaitTrue(() -> processedEvents.existsById(marker.eventId()));

		List<Alert> raised = alertsOf(sensorId);
		assertThat(raised).hasSize(1);
		assertThat(duplicates("prediction.created")).isEqualTo(duplicatesBefore + 1);
		Alert alert = raised.getFirst();
		assertThat(alert.getType()).isEqualTo(RuleType.THRESHOLD);
		assertThat(alert.getSource()).isEqualTo(EventSource.PREDICTION);
		assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
		assertThat(alert.getStatusHistory()).hasSize(1);
		assertThat(alert.getEventTime()).isEqualTo(T0.plusSeconds(6 * 3600));
		assertThat(alert.getPredictedValue()).isEqualTo(4.6);
		assertThat(alert.getThresholdValue()).isEqualTo(4.10);
		assertThat(snapshots.findBySensorIdAndVariableCodeAndTargetTimeAndHorizonHours(sensorId, "CO",
				T0.plusSeconds(6 * 3600), 6)).isPresent();
		assertThat(alertRaised(sensorId)).contains(alert.getId());

		awaitTrue(() -> !activityOf(marker.eventId()).isEmpty());
		assertThat(activityOf(event.eventId())).singleElement().satisfies(recorded -> {
			assertThat(recorded.type()).isEqualTo(Type.PREDICTION);
			assertThat(recorded.predictionId()).isEqualTo(event.predictionId());
			assertThat(recorded.exceedanceProbability()).isEqualTo(0.1);
		});
		assertThat(activity.recent(200)).filteredOn(recorded -> alert.getId().equals(recorded.alertId()))
				.singleElement().satisfies(recorded -> {
					assertThat(recorded.type()).isEqualTo(Type.ALERT);
					assertThat(recorded.alertType()).isEqualTo(RuleType.THRESHOLD);
					assertThat(recorded.severity()).isEqualTo(Severity.CRITICAL);
					assertThat(recorded.value()).isEqualTo(4.6);
					assertThat(recorded.thresholdValue()).isEqualTo(4.10);
				});
	}

	@Test
	void processedObservationIsRecordedOnceInActivity() {
		UUID sensorId = UUID.randomUUID();
		ObservationIngestedEvent event = observation(sensorId, T0, 1.0);

		send(OBSERVATIONS, event);
		awaitTrue(() -> !activityOf(event.eventId()).isEmpty());

		send(OBSERVATIONS, event);
		ObservationIngestedEvent marker = observation(sensorId, T0.plusSeconds(3600), 1.0);
		send(OBSERVATIONS, marker);
		awaitTrue(() -> !activityOf(marker.eventId()).isEmpty());

		assertThat(activityOf(event.eventId())).singleElement().satisfies(recorded -> {
			assertThat(recorded.type()).isEqualTo(Type.OBSERVATION);
			assertThat(recorded.topic()).isEqualTo(OBSERVATIONS);
			assertThat(recorded.sensorId()).isEqualTo(sensorId);
			assertThat(recorded.stationCode()).isEqualTo("AIRQ");
			assertThat(recorded.valueCount()).isEqualTo(1);
		});
	}

	@Test
	void observationFarFromItsForecastRaisesOneOutlier() {
		UUID sensorId = UUID.randomUUID();
		rules.save(outlier(sensorId));
		Instant hour1 = T0.plusSeconds(3600);
		PredictionCreatedEvent forecast = prediction(sensorId, 2.0, 2.5, 0.1, 0.4);
		send(PREDICTIONS, forecast);
		awaitTrue(() -> processedEvents.existsById(forecast.eventId()));

		ObservationIngestedEvent observation = observation(sensorId, hour1, 4.0);
		send(OBSERVATIONS, observation);
		awaitTrue(() -> processedEvents.existsById(observation.eventId()));

		List<Alert> raised = alertsOf(sensorId);
		assertThat(raised).hasSize(1);
		Alert alert = raised.getFirst();
		assertThat(alert.getType()).isEqualTo(RuleType.OUTLIER);
		assertThat(alert.getSource()).isEqualTo(EventSource.OBSERVATION);
		assertThat(alert.getObservedValue()).isEqualTo(4.0);
		assertThat(alert.getPredictedValue()).isEqualTo(2.0);
		assertThat(alert.getResidual()).isEqualTo(2.0);
		assertThat(residuals.findAll()).anySatisfy(point -> {
			assertThat(point.getSensorId()).isEqualTo(sensorId);
			assertThat(point.getTime()).isEqualTo(hour1);
			assertThat(point.getResidual()).isEqualTo(2.0);
			assertThat(point.getSigma()).isEqualTo(0.4);
			assertThat(point.getModelType()).isEqualTo("GRU");
		});

		ObservationIngestedEvent close = observation(sensorId, hour1, 2.5);
		send(OBSERVATIONS, close);
		awaitTrue(() -> processedEvents.existsById(close.eventId()));
		assertThat(alertsOf(sensorId)).hasSize(1);
	}

	@Test
	void probabilityAboveMinimumRaisesOneEarlyWarning() {
		UUID sensorId = UUID.randomUUID();
		rules.save(earlyWarning(sensorId));

		PredictionCreatedEvent likely = prediction(sensorId, 2.0, 3.0, 0.6, 0.4);
		send(PREDICTIONS, likely);
		awaitTrue(() -> processedEvents.existsById(likely.eventId()));
		PredictionCreatedEvent again = prediction(sensorId, 2.0, 3.2, 0.7, 0.4);
		send(PREDICTIONS, again);
		awaitTrue(() -> processedEvents.existsById(again.eventId()));

		List<Alert> raised = alertsOf(sensorId);
		assertThat(raised).hasSize(1);
		Alert alert = raised.getFirst();
		assertThat(alert.getType()).isEqualTo(RuleType.EARLY_WARNING);
		assertThat(alert.getSeverity()).isEqualTo(Severity.WARNING);
		assertThat(alert.getSource()).isEqualTo(EventSource.PREDICTION);
		assertThat(alert.getProbability()).isEqualTo(0.6);
		assertThat(alert.getEventTime()).isEqualTo(T0.plusSeconds(6 * 3600));
	}

	@Test
	void probabilityBelowMinimumRaisesNothing() {
		UUID sensorId = UUID.randomUUID();
		rules.save(earlyWarning(sensorId));

		PredictionCreatedEvent unlikely = prediction(sensorId, 2.0, 3.0, 0.3, 0.4);
		send(PREDICTIONS, unlikely);
		awaitTrue(() -> processedEvents.existsById(unlikely.eventId()));

		assertThat(alertsOf(sensorId)).isEmpty();
	}

	@Test
	void thresholdAlertResolvesWhenLaterObservationIsBackUnderThreshold() {
		UUID sensorId = UUID.randomUUID();
		AlertRule rule = threshold(sensorId);
		rule.setSource(EventSource.OBSERVATION);
		rule.setHorizonHours(null);
		rules.save(rule);

		ObservationIngestedEvent high = observation(sensorId, T0, 5.0);
		send(OBSERVATIONS, high);
		awaitTrue(() -> processedEvents.existsById(high.eventId()));
		assertThat(alertsOf(sensorId)).singleElement().satisfies(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
			assertThat(alert.getRuleId()).isEqualTo(rule.getId());
		});

		ObservationIngestedEvent stillHigh = observation(sensorId, T0.plusSeconds(3600), 4.5);
		send(OBSERVATIONS, stillHigh);
		awaitTrue(() -> processedEvents.existsById(stillHigh.eventId()));
		assertThat(alertsOf(sensorId)).filteredOn(alert -> alert.getStatus() == AlertStatus.RESOLVED).isEmpty();

		ObservationIngestedEvent back = observation(sensorId, T0.plusSeconds(7200), 3.0);
		send(OBSERVATIONS, back);
		awaitTrue(() -> processedEvents.existsById(back.eventId()));

		List<Alert> raised = alertsOf(sensorId);
		assertThat(raised).hasSize(2).allSatisfy(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.RESOLVED);
			assertThat(alert.getStatusHistory()).last().extracting(StatusChange::getStatus)
					.isEqualTo(AlertStatus.RESOLVED);
		});
	}

	@Test
	void earlyWarningIsClosedByTheObservationAtItsTargetTime() {
		double confirmedBefore = earlyWarnings("confirmed");
		double notConfirmedBefore = earlyWarnings("not_confirmed");
		UUID exceeded = UUID.randomUUID();
		UUID stayedLow = UUID.randomUUID();
		for (UUID sensorId : List.of(exceeded, stayedLow)) {
			rules.save(earlyWarning(sensorId));
			rules.save(threshold(sensorId));
			PredictionCreatedEvent likely = prediction(sensorId, 2.0, 3.0, 0.6, 0.4);
			send(PREDICTIONS, likely);
			awaitTrue(() -> processedEvents.existsById(likely.eventId()));
		}
		Instant target = T0.plusSeconds(6 * 3600);

		ObservationIngestedEvent before = observation(exceeded, T0.plusSeconds(3600), 5.0);
		send(OBSERVATIONS, before);
		awaitTrue(() -> processedEvents.existsById(before.eventId()));
		assertThat(alertsOf(exceeded)).singleElement()
				.satisfies(alert -> assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN));

		ObservationIngestedEvent high = observation(exceeded, target, 4.5);
		ObservationIngestedEvent low = observation(stayedLow, target, 3.0);
		send(OBSERVATIONS, high);
		send(OBSERVATIONS, low);
		awaitTrue(() -> processedEvents.existsById(high.eventId()) && processedEvents.existsById(low.eventId()));

		assertThat(alertsOf(exceeded)).singleElement().satisfies(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.RESOLVED);
			assertThat(alert.getThresholdValue()).isEqualTo(4.10);
			assertThat(alert.getModelType()).isEqualTo("GRU");
			assertThat(alert.getObservedValue()).isEqualTo(4.5);
			assertThat(alert.getStatusHistory()).last().extracting(StatusChange::getComment)
					.isEqualTo("dépassement confirmé");
		});
		assertThat(alertsOf(stayedLow)).singleElement().satisfies(alert -> {
			assertThat(alert.getStatus()).isEqualTo(AlertStatus.RESOLVED);
			assertThat(alert.getStatusHistory()).last().extracting(StatusChange::getComment)
					.isEqualTo("non confirmé");
		});
		assertThat(earlyWarnings("confirmed")).isEqualTo(confirmedBefore + 1);
		assertThat(earlyWarnings("not_confirmed")).isEqualTo(notConfirmedBefore + 1);
	}

	private double earlyWarnings(String outcome) {
		return meterRegistry.get("ecosense.early.warning").tag("outcome", outcome).counter().count();
	}

	private double duplicates(String topic) {
		return meterRegistry.get("ecosense.kafka.duplicates").tag("topic", topic).counter().count();
	}

	private void send(String topic, Object event) {
		UUID sensorId = event instanceof PredictionCreatedEvent p ? p.sensorId()
				: ((ObservationIngestedEvent) event).sensorId();
		kafka.send(topic, sensorId.toString(), event).join();
	}

	private List<ActivityEvent> activityOf(UUID eventId) {
		return activity.recent(200).stream().filter(recorded -> eventId.equals(recorded.eventId())).toList();
	}

	private List<Alert> alertsOf(UUID sensorId) {
		return alerts.findAll().stream().filter(alert -> sensorId.equals(alert.getSensorId())).toList();
	}

	private static PredictionCreatedEvent prediction(UUID sensorId, double coAt1h, double coAt6h,
			double probability, double sigma) {
		List<PredictedValue> values = List.of(
				new PredictedValue(1, T0.plusSeconds(3600), "CO", coAt1h, coAt1h - 1, coAt1h + 1),
				new PredictedValue(6, T0.plusSeconds(6 * 3600), "CO", coAt6h, coAt6h - 1, coAt6h + 1),
				new PredictedValue(24, T0.plusSeconds(24 * 3600), "CO", 1.5, 0.5, 2.5));
		return new PredictionCreatedEvent(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), sensorId, "GRU",
				"3.1.1", values, probability, sigma);
	}

	private static ObservationIngestedEvent observation(UUID sensorId, Instant timestamp, double co) {
		return new ObservationIngestedEvent(UUID.randomUUID(), Instant.now(), sensorId, "AIRQ", timestamp,
				List.of(new MeasurementValue("CO", co, "VALID")));
	}

	private static AlertRule threshold(UUID sensorId) {
		AlertRule rule = rule(RuleType.THRESHOLD, sensorId, Severity.CRITICAL);
		rule.setSource(EventSource.PREDICTION);
		rule.setHorizonHours(6);
		rule.setOperator(Comparator.GREATER_THAN);
		rule.setThreshold(4.10);
		return rule;
	}

	private static AlertRule outlier(UUID sensorId) {
		AlertRule rule = rule(RuleType.OUTLIER, sensorId, Severity.WARNING);
		rule.setSource(EventSource.OBSERVATION);
		rule.setSigmaFactor(3.0);
		return rule;
	}

	private static AlertRule earlyWarning(UUID sensorId) {
		AlertRule rule = rule(RuleType.EARLY_WARNING, sensorId, Severity.WARNING);
		rule.setSource(EventSource.PREDICTION);
		rule.setHorizonHours(6);
		rule.setProbabilityMin(0.43);
		return rule;
	}

	private static AlertRule rule(RuleType type, UUID sensorId, Severity severity) {
		AlertRule rule = new AlertRule();
		rule.setName(type + " " + sensorId);
		rule.setType(type);
		rule.setSensorId(sensorId);
		rule.setVariableCode("CO");
		rule.setSeverity(severity);
		return rule;
	}

	private static List<String> alertRaised(UUID sensorId) {
		Properties props = new Properties();
		props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
		props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
		props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		List<String> payloads = new ArrayList<>();
		try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
			consumer.subscribe(List.of(ALERTS));
			long deadline = System.currentTimeMillis() + 15_000;
			while (payloads.isEmpty() && System.currentTimeMillis() < deadline) {
				for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(250))) {
					if (sensorId.toString().equals(record.key())) {
						payloads.add(record.value());
					}
				}
			}
		}
		return payloads.stream().map(AlertEvaluationTest::alertId).toList();
	}

	private static String alertId(String payload) {
		int start = payload.indexOf("\"alertId\":\"") + "\"alertId\":\"".length();
		return payload.substring(start, payload.indexOf('"', start));
	}

	private static void awaitTrue(BooleanSupplier condition) {
		long deadline = System.currentTimeMillis() + 20_000;
		while (!condition.getAsBoolean()) {
			if (System.currentTimeMillis() > deadline) {
				throw new AssertionError("Condition not met within 20 s");
			}
			try {
				Thread.sleep(200);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				throw new AssertionError(ex);
			}
		}
	}

}
