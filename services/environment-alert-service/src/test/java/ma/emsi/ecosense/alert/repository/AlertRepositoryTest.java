package ma.emsi.ecosense.alert.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

import ma.emsi.ecosense.alert.config.MongoConfig;
import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.document.Comparator;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.ForecastSnapshot;
import ma.emsi.ecosense.alert.document.ProcessedEvent;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;
import ma.emsi.ecosense.alert.document.StatusChange;

@DataMongoTest(properties = "spring.cloud.config.enabled=false")
@Import(MongoConfig.class)
@Testcontainers
class AlertRepositoryTest {

	@Container
	@ServiceConnection
	static MongoDBContainer mongo = new MongoDBContainer("mongo:7.0");

	@Autowired
	AlertRuleRepository rules;

	@Autowired
	AlertRepository alerts;

	@Autowired
	ForecastSnapshotRepository snapshots;

	@Autowired
	ProcessedEventRepository processedEvents;

	@Autowired
	MongoTemplate mongoTemplate;

	@BeforeEach
	void clean() {
		rules.deleteAll();
		alerts.deleteAll();
		snapshots.deleteAll();
		processedEvents.deleteAll();
	}

	@Test
	void createsIndexesDeclaredInSchema() {
		assertThat(indexNames("alert_rules")).contains("sensorId_1_variableCode_1_enabled_1");
		assertThat(indexNames("alerts")).contains("status_1_raisedAt_-1", "sensorId_1_eventTime_-1");

		List<IndexInfo> snapshotIndexes = mongoTemplate.indexOps("forecast_snapshots").getIndexInfo();
		assertThat(snapshotIndexes).anySatisfy(i -> {
			assertThat(i.getName()).isEqualTo("sensorId_1_variableCode_1_targetTime_1_horizonHours_1");
			assertThat(i.isUnique()).isTrue();
		});
		assertThat(snapshotIndexes).anySatisfy(i -> {
			assertThat(i.getName()).isEqualTo("targetTime_1");
			assertThat(i.getExpireAfter()).contains(Duration.ofDays(2));
		});
		assertThat(mongoTemplate.indexOps("processed_events").getIndexInfo()).anySatisfy(i -> {
			assertThat(i.getName()).isEqualTo("processedAt_1");
			assertThat(i.getExpireAfter()).contains(Duration.ofDays(7));
		});
	}

	@Test
	void findsEnabledRulesForSensorVariable() {
		UUID sensorId = UUID.randomUUID();
		AlertRule rule = rule(sensorId, "CO(GT)", 4.10);
		AlertRule disabled = rule(sensorId, "CO(GT)", 5.0);
		disabled.setEnabled(false);
		rules.saveAll(List.of(rule, disabled, rule(sensorId, "T", 20.24)));

		List<AlertRule> found = rules.findBySensorIdAndVariableCodeAndEnabledTrue(sensorId, "CO(GT)");

		assertThat(found).singleElement().satisfies(r -> {
			assertThat(r.getThreshold()).isEqualTo(4.10);
			assertThat(r.getCreatedAt()).isNotNull();
			assertThat(r.matches(4.5)).isTrue();
			assertThat(r.matches(3.9)).isFalse();
		});
	}

	@Test
	void keepsAlertStatusHistory() {
		UUID sensorId = UUID.randomUUID();
		Alert alert = new Alert();
		alert.setSensorId(sensorId);
		alert.setVariableCode("CO(GT)");
		alert.setType(RuleType.THRESHOLD);
		alert.setSeverity(Severity.WARNING);
		alert.setSource(EventSource.OBSERVATION);
		alert.setEventTime(Instant.parse("2005-03-01T12:00:00Z"));
		alert.setObservedValue(4.6);
		alert.setThresholdValue(4.10);
		alert.open(Instant.parse("2005-03-01T12:00:05Z"));
		alert.acknowledge("analyst");
		alerts.save(alert);

		Alert stored = alerts.findBySensorIdOrderByEventTimeDesc(sensorId, PageRequest.of(0, 10))
				.getContent().get(0);
		assertThat(stored.getStatus()).isEqualTo(AlertStatus.ACKNOWLEDGED);
		assertThat(stored.getStatusHistory()).extracting(StatusChange::getStatus, StatusChange::getChangedBy)
				.containsExactly(
						org.assertj.core.groups.Tuple.tuple(AlertStatus.OPEN, "system"),
						org.assertj.core.groups.Tuple.tuple(AlertStatus.ACKNOWLEDGED, "analyst"));
		assertThat(alerts.findByStatusOrderByRaisedAtDesc(AlertStatus.ACKNOWLEDGED, PageRequest.of(0, 10)))
				.hasSize(1);
	}

	@Test
	void rejectsDuplicateForecastSnapshot() {
		UUID sensorId = UUID.randomUUID();
		Instant target = Instant.now().plus(Duration.ofHours(6));
		snapshots.save(snapshot(sensorId, target));

		assertThat(snapshots.findBySensorIdAndVariableCodeAndTargetTimeAndHorizonHours(sensorId, "CO(GT)", target, 6))
				.hasValueSatisfying(s -> assertThat(s.getResidualSigma1h()).isEqualTo(0.42));
		assertThatThrownBy(() -> snapshots.save(snapshot(sensorId, target)))
				.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	void detectsAlreadyProcessedEvents() {
		UUID eventId = UUID.randomUUID();
		processedEvents.save(new ProcessedEvent(eventId));

		assertThat(processedEvents.existsById(eventId)).isTrue();
		assertThat(processedEvents.existsById(UUID.randomUUID())).isFalse();
		assertThat(mongoTemplate.getCollection("processed_events").find().first().get("_id"))
				.isEqualTo(eventId);
	}

	private List<String> indexNames(String collection) {
		return mongoTemplate.indexOps(collection).getIndexInfo().stream().map(IndexInfo::getName).toList();
	}

	private static AlertRule rule(UUID sensorId, String variable, double threshold) {
		AlertRule rule = new AlertRule();
		rule.setName("Seuil " + variable);
		rule.setType(RuleType.THRESHOLD);
		rule.setSensorId(sensorId);
		rule.setVariableCode(variable);
		rule.setSource(EventSource.OBSERVATION);
		rule.setOperator(Comparator.GREATER_THAN);
		rule.setThreshold(threshold);
		rule.setSeverity(Severity.WARNING);
		rule.setCreatedBy("admin");
		return rule;
	}

	private static ForecastSnapshot snapshot(UUID sensorId, Instant target) {
		ForecastSnapshot s = new ForecastSnapshot();
		s.setPredictionId(UUID.randomUUID());
		s.setSensorId(sensorId);
		s.setVariableCode("CO(GT)");
		s.setTargetTime(target);
		s.setHorizonHours(6);
		s.setPredictedValue(3.2);
		s.setLowerBound(2.5);
		s.setUpperBound(3.9);
		s.setExceedanceProbability(0.31);
		s.setResidualSigma1h(0.42);
		s.setModelType("TRANSFORMER");
		return s;
	}

}
