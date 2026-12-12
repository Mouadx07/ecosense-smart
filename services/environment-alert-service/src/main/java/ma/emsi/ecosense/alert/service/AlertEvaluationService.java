package ma.emsi.ecosense.alert.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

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

	private final AlertRuleRepository ruleRepository;

	private final AlertRepository alertRepository;

	private final ForecastSnapshotRepository snapshotRepository;

	private final ResidualPointRepository residualRepository;

	private final ProcessedEventRepository processedEventRepository;

	private final AlertEventPublisher publisher;

	public AlertEvaluationService(AlertRuleRepository ruleRepository, AlertRepository alertRepository,
			ForecastSnapshotRepository snapshotRepository, ResidualPointRepository residualRepository,
			ProcessedEventRepository processedEventRepository, AlertEventPublisher publisher) {
		this.ruleRepository = ruleRepository;
		this.alertRepository = alertRepository;
		this.snapshotRepository = snapshotRepository;
		this.residualRepository = residualRepository;
		this.processedEventRepository = processedEventRepository;
		this.publisher = publisher;
	}

	public void evaluateForecast(PredictionCreatedEvent event) {
		if (processedEventRepository.existsById(event.eventId())) {
			return;
		}
		for (PredictedValue value : event.values()) {
			saveSnapshot(event, value);
		}
		for (PredictedValue value : event.values()) {
			evaluateForecastThresholds(event.sensorId(), value);
			evaluateEarlyWarning(event, value);
		}
		processedEventRepository.save(new ProcessedEvent(event.eventId()));
	}

	public void evaluate(ObservationIngestedEvent event) {
		if (processedEventRepository.existsById(event.eventId())) {
			return;
		}
		for (MeasurementValue value : event.values()) {
			if (value.value() == null || !VALID.equals(value.quality())) {
				continue;
			}
			evaluateObservationThresholds(event, value);
			snapshotRepository.findBySensorIdAndVariableCodeAndTargetTimeAndHorizonHours(event.sensorId(),
					value.variableCode(), event.timestamp(), 1)
					.ifPresent(snapshot -> evaluateResidual(event, value, snapshot));
		}
		processedEventRepository.save(new ProcessedEvent(event.eventId()));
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
			raise(alert, value.value());
		}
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
		Alert saved = alertRepository.save(alert);
		publisher.publish(Objects.requireNonNull(saved), value);
	}

}
