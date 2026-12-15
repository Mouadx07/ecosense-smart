package ma.emsi.ecosense.alert.service;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.ForecastSnapshot;
import ma.emsi.ecosense.alert.document.ProcessedEvent;
import ma.emsi.ecosense.alert.document.ResidualPoint;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent.MeasurementValue;
import ma.emsi.ecosense.alert.event.PredictionCreatedEvent;
import ma.emsi.ecosense.alert.event.PredictionCreatedEvent.PredictedValue;
import ma.emsi.ecosense.alert.messaging.AlertEventPublisher;
import ma.emsi.ecosense.alert.repository.AlertRepository;
import ma.emsi.ecosense.alert.repository.AlertRuleRepository;
import ma.emsi.ecosense.alert.repository.ForecastSnapshotRepository;
import ma.emsi.ecosense.alert.repository.ProcessedEventRepository;
import ma.emsi.ecosense.alert.repository.ResidualPointRepository;

@Service
public class AlertEvaluationService {

	private static final int EARLY_WARNING_HORIZON = 6;

	private static final String VALID = "VALID";

	private static final Set<AlertStatus> ACTIVE = EnumSet.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED);

	static final String CONFIRMED = "dépassement confirmé";

	static final String NOT_CONFIRMED = "non confirmé";

	static final String BACK_UNDER_THRESHOLD = "retour sous le seuil";

	private final AlertRuleRepository ruleRepository;

	private final AlertRepository alertRepository;

	private final ForecastSnapshotRepository snapshotRepository;

	private final ResidualPointRepository residualRepository;

	private final ProcessedEventRepository processedEventRepository;

	private final AlertEventPublisher publisher;

	private final AlertStreamService stream;

	private final Counter earlyWarningConfirmed;

	private final Counter earlyWarningNotConfirmed;

	private final Counter duplicateObservations;

	private final Counter duplicatePredictions;

	private final ObservationRegistry observationRegistry;

	public AlertEvaluationService(AlertRuleRepository ruleRepository, AlertRepository alertRepository,
			ForecastSnapshotRepository snapshotRepository, ResidualPointRepository residualRepository,
			ProcessedEventRepository processedEventRepository, AlertEventPublisher publisher,
			AlertStreamService stream, MeterRegistry meterRegistry, ObservationRegistry observationRegistry) {
		this.ruleRepository = ruleRepository;
		this.alertRepository = alertRepository;
		this.snapshotRepository = snapshotRepository;
		this.residualRepository = residualRepository;
		this.processedEventRepository = processedEventRepository;
		this.publisher = publisher;
		this.stream = stream;
		this.earlyWarningConfirmed = earlyWarningCounter(meterRegistry, "confirmed");
		this.earlyWarningNotConfirmed = earlyWarningCounter(meterRegistry, "not_confirmed");
		this.duplicateObservations = duplicateCounter(meterRegistry, "observation.ingested");
		this.duplicatePredictions = duplicateCounter(meterRegistry, "prediction.created");
		this.observationRegistry = observationRegistry;
	}

	private static Counter duplicateCounter(MeterRegistry registry, String topic) {
		return Counter.builder("ecosense.kafka.duplicates")
				.description("Kafka events skipped because their eventId was already processed")
				.tag("topic", topic)
				.register(registry);
	}

	private static Counter earlyWarningCounter(MeterRegistry registry, String outcome) {
		return Counter.builder("ecosense.early.warning")
				.description("EARLY_WARNING alerts checked against the observation at their target time")
				.tag("outcome", outcome)
				.register(registry);
	}

	public boolean evaluateForecast(PredictionCreatedEvent event) {
		if (processedEventRepository.existsById(event.eventId())) {
			duplicatePredictions.increment();
			return false;
		}
		ruleEvaluation("forecast").observe(() -> {
			for (PredictedValue value : event.values()) {
				saveSnapshot(event, value);
			}
			for (PredictedValue value : event.values()) {
				evaluateForecastThresholds(event.sensorId(), value);
				evaluateEarlyWarning(event, value);
			}
		});
		processedEventRepository.save(new ProcessedEvent(event.eventId()));
		return true;
	}

	public boolean evaluate(ObservationIngestedEvent event) {
		if (processedEventRepository.existsById(event.eventId())) {
			duplicateObservations.increment();
			return false;
		}
		ruleEvaluation("observation").observe(() -> {
			for (MeasurementValue value : event.values()) {
				if (value.value() == null || !VALID.equals(value.quality())) {
					continue;
				}
				resolveThresholdAlerts(event, value);
				closeEarlyWarnings(event, value);
				evaluateObservationThresholds(event, value);
				snapshotRepository.findBySensorIdAndVariableCodeAndTargetTimeAndHorizonHours(event.sensorId(),
						value.variableCode(), event.timestamp(), 1)
						.ifPresent(snapshot -> evaluateResidual(event, value, snapshot));
			}
		});
		processedEventRepository.save(new ProcessedEvent(event.eventId()));
		return true;
	}

	private Observation ruleEvaluation(String source) {
		return Observation.createNotStarted("ecosense.alert.evaluation", observationRegistry)
				.contextualName("alert rule evaluation")
				.lowCardinalityKeyValue("source", source);
	}

	private void saveSnapshot(PredictionCreatedEvent event, PredictedValue value) {
		ForecastSnapshot snapshot = snapshotRepository
				.findBySensorIdAndVariableCodeAndTargetTimeAndHorizonHours(event.sensorId(), value.variableCode(),
						value.targetTime(), value.horizonHours())
				.orElseGet(ForecastSnapshot::new);
		snapshot.setPredictionId(event.predictionId());
		snapshot.setSensorId(event.sensorId());
		snapshot.setVariableCode(value.variableCode());
		snapshot.setTargetTime(value.targetTime());
		snapshot.setHorizonHours(value.horizonHours());
		snapshot.setPredictedValue(value.value());
		snapshot.setLowerBound(value.lowerBound());
		snapshot.setUpperBound(value.upperBound());
		snapshot.setExceedanceProbability(event.exceedanceProbability());
		snapshot.setResidualSigma1h(event.residualSigma1h());
		snapshot.setModelType(event.modelType());
		snapshotRepository.save(snapshot);
	}

	private void evaluateForecastThresholds(UUID sensorId, PredictedValue value) {
		for (AlertRule rule : rules(RuleType.THRESHOLD, sensorId, value.variableCode())) {
			if (!appliesTo(rule, EventSource.PREDICTION)
					|| (rule.getHorizonHours() != null && rule.getHorizonHours() != value.horizonHours())
					|| !rule.matches(value.value())) {
				continue;
			}
			Alert alert = newAlert(rule, sensorId, value.variableCode(), EventSource.PREDICTION, value.targetTime());
			alert.setPredictedValue(value.value());
			alert.setThresholdValue(rule.getThreshold());
			raise(alert, value.value());
		}
	}

	private void evaluateEarlyWarning(PredictionCreatedEvent event, PredictedValue value) {
		Double probability = event.exceedanceProbability();
		if (probability == null) {
			return;
		}
		for (AlertRule rule : rules(RuleType.EARLY_WARNING, event.sensorId(), value.variableCode())) {
			int horizon = rule.getHorizonHours() != null ? rule.getHorizonHours() : EARLY_WARNING_HORIZON;
			if (horizon != value.horizonHours() || rule.getProbabilityMin() == null
					|| probability < rule.getProbabilityMin()) {
				continue;
			}
			Alert alert = newAlert(rule, event.sensorId(), value.variableCode(), EventSource.PREDICTION,
					value.targetTime());
			if (rule.getSeverity() == null) {
				alert.setSeverity(Severity.WARNING);
			}
			alert.setPredictedValue(value.value());
			alert.setProbability(probability);
			alert.setModelType(event.modelType());
			alert.setThresholdValue(exceedanceThreshold(rule, event.sensorId(), value.variableCode()));
			raise(alert, value.value());
		}
	}

	// The exceedance probability refers to the target threshold (threshold_p90), held by the
	// EARLY_WARNING rule itself or else by the THRESHOLD rule of the same variable.
	private Double exceedanceThreshold(AlertRule earlyWarning, UUID sensorId, String variableCode) {
		if (earlyWarning.getThreshold() != null) {
			return earlyWarning.getThreshold();
		}
		return rules(RuleType.THRESHOLD, sensorId, variableCode).stream()
				.map(AlertRule::getThreshold)
				.filter(Objects::nonNull)
				.findFirst()
				.orElse(null);
	}

	private void resolveThresholdAlerts(ObservationIngestedEvent event, MeasurementValue value) {
		for (Alert alert : activeAlerts(RuleType.THRESHOLD, event.sensorId(), value.variableCode())) {
			if (alert.getEventTime().isAfter(event.timestamp()) || stillExceeded(alert, value.value())) {
				continue;
			}
			alert.resolve(BACK_UNDER_THRESHOLD);
			stream.broadcast(alertRepository.save(alert));
		}
	}

	private boolean stillExceeded(Alert alert, double value) {
		AlertRule rule = alert.getRuleId() == null ? null : ruleRepository.findById(alert.getRuleId()).orElse(null);
		if (rule != null && rule.getThreshold() != null && rule.getOperator() != null) {
			return rule.matches(value);
		}
		return alert.getThresholdValue() == null || value > alert.getThresholdValue();
	}

	private void closeEarlyWarnings(ObservationIngestedEvent event, MeasurementValue value) {
		for (Alert alert : activeAlerts(RuleType.EARLY_WARNING, event.sensorId(), value.variableCode())) {
			if (!alert.getEventTime().equals(event.timestamp())) {
				continue;
			}
			Double threshold = alert.getThresholdValue();
			boolean confirmed = threshold != null && value.value() > threshold;
			(confirmed ? earlyWarningConfirmed : earlyWarningNotConfirmed).increment();
			alert.setObservedValue(value.value());
			alert.resolve(confirmed ? CONFIRMED : NOT_CONFIRMED);
			stream.broadcast(alertRepository.save(alert));
		}
	}

	private List<Alert> activeAlerts(RuleType type, UUID sensorId, String variableCode) {
		return alertRepository.findBySensorIdAndVariableCodeAndTypeAndStatusIn(sensorId, variableCode, type, ACTIVE);
	}

	private void evaluateObservationThresholds(ObservationIngestedEvent event, MeasurementValue value) {
		for (AlertRule rule : rules(RuleType.THRESHOLD, event.sensorId(), value.variableCode())) {
			if (!appliesTo(rule, EventSource.OBSERVATION) || !rule.matches(value.value())) {
				continue;
			}
			Alert alert = newAlert(rule, event.sensorId(), value.variableCode(), EventSource.OBSERVATION,
					event.timestamp());
			alert.setObservedValue(value.value());
			alert.setThresholdValue(rule.getThreshold());
			raise(alert, value.value());
		}
	}

	private void evaluateResidual(ObservationIngestedEvent event, MeasurementValue value, ForecastSnapshot snapshot) {
		double residual = value.value() - snapshot.getPredictedValue();
		Double sigma = snapshot.getResidualSigma1h();
		residualRepository.save(new ResidualPoint(event.sensorId(), value.variableCode(), snapshot.getModelType(),
				event.timestamp(), residual, sigma));
		if (sigma == null || sigma <= 0) {
			return;
		}
		for (AlertRule rule : rules(RuleType.OUTLIER, event.sensorId(), value.variableCode())) {
			if (rule.getSigmaFactor() == null || Math.abs(residual) <= rule.getSigmaFactor() * sigma) {
				continue;
			}
			Alert alert = newAlert(rule, event.sensorId(), value.variableCode(), EventSource.OBSERVATION,
					event.timestamp());
			alert.setObservedValue(value.value());
			alert.setPredictedValue(snapshot.getPredictedValue());
			alert.setThresholdValue(rule.getSigmaFactor() * sigma);
			alert.setResidual(residual);
			raise(alert, value.value());
		}
	}

	private List<AlertRule> rules(RuleType type, UUID sensorId, String variableCode) {
		return ruleRepository.findByTypeAndVariableCodeAndEnabledTrue(type, variableCode).stream()
				.filter(rule -> rule.getSensorId() == null || rule.getSensorId().equals(sensorId))
				.toList();
	}

	private static boolean appliesTo(AlertRule rule, EventSource source) {
		return rule.getSource() == null || rule.getSource() == source;
	}

	private static Alert newAlert(AlertRule rule, UUID sensorId, String variableCode, EventSource source,
			Instant eventTime) {
		Alert alert = new Alert();
		alert.setRuleId(rule.getId());
		alert.setSensorId(sensorId);
		alert.setVariableCode(variableCode);
		alert.setType(rule.getType());
		alert.setSeverity(rule.getSeverity());
		alert.setSource(source);
		alert.setEventTime(eventTime);
		return alert;
	}

	private void raise(Alert alert, double value) {
		boolean alreadyOpen = alertRepository.existsBySensorIdAndVariableCodeAndTypeAndSourceAndEventTimeAndStatus(
				alert.getSensorId(), alert.getVariableCode(), alert.getType(), alert.getSource(), alert.getEventTime(),
				AlertStatus.OPEN);
		if (alreadyOpen) {
			return;
		}
		alert.open(Instant.now());
		Alert saved = Objects.requireNonNull(alertRepository.save(alert));
		stream.broadcast(saved);
		publisher.publish(saved, value);
	}

}
