package ma.emsi.ecosense.prediction.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import ma.emsi.ecosense.prediction.entity.DatasetType;
import ma.emsi.ecosense.prediction.entity.ForecastEvaluation;
import ma.emsi.ecosense.prediction.entity.ModelType;
import ma.emsi.ecosense.prediction.entity.PredictedValue;
import ma.emsi.ecosense.prediction.entity.Prediction;
import ma.emsi.ecosense.prediction.entity.PredictionRequest;
import ma.emsi.ecosense.prediction.entity.PredictionSchedule;
import ma.emsi.ecosense.prediction.entity.PredictionStatus;
import ma.emsi.ecosense.prediction.entity.ProcessedEvent;
import ma.emsi.ecosense.prediction.entity.TriggerType;

@DataJpaTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class PredictionRepositoryTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

	@Autowired
	PredictionScheduleRepository schedules;

	@Autowired
	PredictionRequestRepository requests;

	@Autowired
	PredictionRepository predictions;

	@Autowired
	ForecastEvaluationRepository evaluations;

	@Autowired
	ProcessedEventRepository processedEvents;

	@Autowired
	TestEntityManager em;

	@Test
	void persistsCompletedPredictionWithIntervalsAndEvaluation() {
		UUID sensorId = UUID.randomUUID();
		PredictionSchedule schedule = new PredictionSchedule();
		schedule.setSensorId(sensorId);
		schedule.setModelType(ModelType.TRANSFORMER_MT);
		schedule.setCronExpression("0 0 * * * *");
		schedule.setCreatedBy("admin");
		schedules.save(schedule);

		PredictionRequest request = new PredictionRequest();
		request.setSensorId(sensorId);
		request.setDataset(DatasetType.UCI_AIR_QUALITY);
		request.setModelType(ModelType.TRANSFORMER_MT);
		request.setTrigger(TriggerType.SCHEDULED);
		request.setSchedule(schedule);
		request.setRequestedBy("scheduler");
		requests.save(request);

		Instant end = Instant.parse("2005-03-01T12:00:00Z");
		Prediction prediction = new Prediction();
		prediction.setModelVersion("3.1.1");
		prediction.setWindowStart(end.minus(23, ChronoUnit.HOURS));
		prediction.setWindowEnd(end);
		prediction.setLatencyMs(42.5);
		prediction.setExceedanceProbability(0.37);
		prediction.addValue(value(1, end, "CO(GT)", 2.1, 1.6, 2.6));
		prediction.addValue(value(1, end, "T", 14.2, null, null));
		prediction.addValue(value(6, end, "CO(GT)", 2.8, 1.9, 3.7));
		request.complete(prediction);
		predictions.save(prediction);
		em.flush();

		ForecastEvaluation evaluation = new ForecastEvaluation();
		evaluation.setPredictedValue(prediction.getValues().get(0));
		evaluation.setObservedValue(2.4);
		evaluation.setAbsoluteError(0.3);
		evaluations.save(evaluation);
		em.flush();
		em.clear();

		PredictionRequest stored = requests.findById(request.getId()).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo(PredictionStatus.COMPLETED);
		assertThat(stored.getRequestedAt()).isNotNull();
		assertThat(stored.getSchedule().getId()).isEqualTo(schedule.getId());

		Prediction loaded = predictions.findByRequestId(request.getId()).orElseThrow();
		assertThat(loaded.getExceedanceProbability()).isEqualTo(0.37);
		assertThat(loaded.getCreatedAt()).isNotNull();
		assertThat(loaded.getValues())
				.extracting(PredictedValue::getHorizonHours, PredictedValue::getVariableCode,
						PredictedValue::getLowerBound, PredictedValue::getUpperBound)
				.containsExactly(
						tuple(1, "CO(GT)", 1.6, 2.6),
						tuple(1, "T", null, null),
						tuple(6, "CO(GT)", 1.9, 3.7));
		assertThat(loaded.getValues().get(0).getEvaluation().getAbsoluteError()).isEqualTo(0.3);
	}

	@Test
	void recordsFailureReason() {
		PredictionRequest request = new PredictionRequest();
		request.setSensorId(UUID.randomUUID());
		request.setDataset(DatasetType.JENA_CLIMATE);
		request.setModelType(ModelType.GRU);
		request.setTrigger(TriggerType.MANUAL);
		request.setRequestedBy("analyst");
		request.fail("Window incomplete");
		requests.saveAndFlush(request);
		em.clear();

		PredictionRequest stored = requests.findById(request.getId()).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo(PredictionStatus.FAILED);
		assertThat(stored.getErrorMessage()).isEqualTo("Window incomplete");
	}

	@Test
	void detectsAlreadyProcessedEvents() {
		UUID eventId = UUID.randomUUID();
		processedEvents.saveAndFlush(new ProcessedEvent(eventId));

		assertThat(processedEvents.existsById(eventId)).isTrue();
		assertThat(processedEvents.existsById(UUID.randomUUID())).isFalse();
	}

	private static PredictedValue value(int horizon, Instant end, String code, double v, Double lower,
			Double upper) {
		PredictedValue pv = new PredictedValue();
		pv.setHorizonHours(horizon);
		pv.setTargetTime(end.plus(horizon, ChronoUnit.HOURS));
		pv.setVariableCode(code);
		pv.setValue(v);
		pv.setLowerBound(lower);
		pv.setUpperBound(upper);
		return pv;
	}

}
