package ma.emsi.ecosense.alert.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.document.ResidualPoint;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;
import ma.emsi.ecosense.alert.repository.AlertRepository;
import ma.emsi.ecosense.alert.repository.AlertRuleRepository;
import ma.emsi.ecosense.alert.repository.ResidualPointRepository;

@SpringBootTest(properties = {
		"spring.cloud.config.enabled=false",
		"spring.cloud.consul.enabled=false",
		"management.tracing.export.enabled=false" })
@ActiveProfiles("test")
class ModelDriftMonitorTest {

	private static final String MODEL = "GRU";

	@ServiceConnection
	static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

	@ServiceConnection
	static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

	static {
		MONGO.start();
		KAFKA.start();
	}

	@Autowired
	ModelDriftMonitor monitor;

	@Autowired
	AlertRuleRepository rules;

	@Autowired
	AlertRepository alerts;

	@Autowired
	ResidualPointRepository residuals;

	@Autowired
	MeterRegistry meterRegistry;

	@Test
	void driftRaisesOneAlertThenResolvesWhenResidualsShrink() {
		UUID sensorId = UUID.randomUUID();
		rules.save(driftRule(sensorId));
		Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
		List<ResidualPoint> drifting = residuals.saveAll(points(sensorId, now, 48, 2.0));

		monitor.evaluate(now);
		monitor.evaluate(now);

		List<Alert> raised = alertsOf(sensorId);
		assertThat(raised).hasSize(1);
		Alert alert = raised.getFirst();
		assertThat(alert.getType()).isEqualTo(RuleType.MODEL_DRIFT);
		assertThat(alert.getStatus()).isEqualTo(AlertStatus.OPEN);
		assertThat(alert.getSeverity()).isEqualTo(Severity.WARNING);
		assertThat(alert.getModelType()).isEqualTo(MODEL);
		assertThat(alert.getDriftRatio()).isCloseTo(2.0, offset(1e-9));
		assertThat(ratioGauge(sensorId).value()).isCloseTo(2.0, offset(1e-9));

		residuals.deleteAll(drifting);
		residuals.saveAll(points(sensorId, now, 48, 0.8));
		monitor.evaluate(now);

		Alert resolved = alerts.findById(alert.getId()).orElseThrow();
		assertThat(resolved.getStatus()).isEqualTo(AlertStatus.RESOLVED);
		assertThat(resolved.getDriftRatio()).isCloseTo(0.8, offset(1e-9));
		assertThat(alertsOf(sensorId)).hasSize(1);
		assertThat(ratioGauge(sensorId).value()).isCloseTo(0.8, offset(1e-9));
	}

	@Test
	void fewerThanMinimumPointsRaisesNothing() {
		UUID sensorId = UUID.randomUUID();
		rules.save(driftRule(sensorId));
		Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
		residuals.saveAll(points(sensorId, now, 23, 2.0));

		monitor.evaluate(now);

		assertThat(alertsOf(sensorId)).isEmpty();
		assertThat(meterRegistry.find("ecosense.model.drift.ratio").tag("sensor", sensorId.toString()).gauge())
				.isNull();
	}

	private List<Alert> alertsOf(UUID sensorId) {
		return alerts.findAll().stream().filter(a -> sensorId.equals(a.getSensorId())).toList();
	}

	private Gauge ratioGauge(UUID sensorId) {
		return meterRegistry.get("ecosense.model.drift.ratio")
				.tag("sensor", sensorId.toString())
				.tag("variable", "CO")
				.tag("model", MODEL)
				.gauge();
	}

	// Alternating signs keep the RMSE equal to the absolute residual.
	private static List<ResidualPoint> points(UUID sensorId, Instant now, int count, double residual) {
		return IntStream.range(0, count)
				.mapToObj(i -> new ResidualPoint(sensorId, "CO", MODEL, now.minus(i, ChronoUnit.HOURS),
						i % 2 == 0 ? residual : -residual, 1.0))
				.toList();
	}

	private static AlertRule driftRule(UUID sensorId) {
		AlertRule rule = new AlertRule();
		rule.setName("Drift " + sensorId);
		rule.setType(RuleType.MODEL_DRIFT);
		rule.setSensorId(sensorId);
		rule.setVariableCode("CO");
		rule.setDriftRatio(1.5);
		rule.setDriftWindowHours(72);
		rule.setSeverity(Severity.WARNING);
		return rule;
	}

}
