package ma.emsi.ecosense.alert.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertRule;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.ResidualPoint;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;
import ma.emsi.ecosense.alert.messaging.AlertEventPublisher;
import ma.emsi.ecosense.alert.repository.AlertRepository;
import ma.emsi.ecosense.alert.repository.AlertRuleRepository;
import ma.emsi.ecosense.alert.repository.ResidualPointRepository;

@Service
public class ModelDriftMonitor {

	static final String DRIFT_OVER = "dérive résorbée";

	private static final Set<AlertStatus> ACTIVE = EnumSet.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED);

	private final AlertRuleRepository ruleRepository;

	private final AlertRepository alertRepository;

	private final ResidualPointRepository residualRepository;

	private final AlertEventPublisher publisher;

	private final AlertStreamService stream;

	private final MeterRegistry meterRegistry;

	private final int defaultWindowHours;

	private final int minPoints;

	private final Map<Key, AtomicReference<Double>> ratios = new ConcurrentHashMap<>();

	public ModelDriftMonitor(AlertRuleRepository ruleRepository, AlertRepository alertRepository,
			ResidualPointRepository residualRepository, AlertEventPublisher publisher, AlertStreamService stream,
			MeterRegistry meterRegistry, @Value("${ecosense.drift.window-hours:72}") int defaultWindowHours,
			@Value("${ecosense.drift.min-points:24}") int minPoints) {
		this.ruleRepository = ruleRepository;
		this.alertRepository = alertRepository;
		this.residualRepository = residualRepository;
		this.publisher = publisher;
		this.stream = stream;
		this.meterRegistry = meterRegistry;
		this.defaultWindowHours = defaultWindowHours;
		this.minPoints = minPoints;
	}

	@Scheduled(cron = "${ecosense.drift.cron:0 0 * * * *}")
	public void run() {
		evaluate(Instant.now());
	}

	public void evaluate(Instant now) {
		for (AlertRule rule : ruleRepository.findByTypeAndEnabledTrue(RuleType.MODEL_DRIFT)) {
			if (rule.getDriftRatio() != null) {
				evaluate(rule, now);
			}
		}
	}

	private void evaluate(AlertRule rule, Instant now) {
		int windowHours = rule.getDriftWindowHours() != null ? rule.getDriftWindowHours() : defaultWindowHours;
		Instant from = now.minus(Duration.ofHours(windowHours));
		Map<Key, List<ResidualPoint>> byKey = residualRepository
				.findByVariableCodeAndTimeAfter(rule.getVariableCode(), from)
				.stream()
				.filter(point -> !point.getTime().isAfter(now) && point.getModelType() != null
						&& point.getSigma() != null && point.getSigma() > 0)
				.filter(point -> rule.getSensorId() == null || rule.getSensorId().equals(point.getSensorId()))
				.collect(Collectors.groupingBy(Key::of));
		byKey.forEach((key, points) -> {
			if (points.size() >= minPoints) {
				double ratio = ratio(points);
				gauge(key).set(ratio);
				Instant latest = points.stream().map(ResidualPoint::getTime).max(Comparator.naturalOrder()).orElse(now);
				apply(rule, key, ratio, latest);
			}
		});
	}

	private static double ratio(List<ResidualPoint> points) {
		double meanSquare = points.stream().mapToDouble(p -> p.getResidual() * p.getResidual()).average().orElse(0);
		double meanSigma = points.stream().mapToDouble(ResidualPoint::getSigma).average().orElse(1);
		return Math.sqrt(meanSquare) / meanSigma;
	}

	private void apply(AlertRule rule, Key key, double ratio, Instant latest) {
		List<Alert> active = alertRepository.findBySensorIdAndVariableCodeAndTypeAndModelTypeAndStatusIn(
				key.sensorId(), key.variableCode(), RuleType.MODEL_DRIFT, key.modelType(), ACTIVE);
		if (ratio <= rule.getDriftRatio()) {
			for (Alert alert : active) {
				alert.setDriftRatio(ratio);
				alert.resolve(DRIFT_OVER);
				stream.broadcast(alertRepository.save(alert));
			}
			return;
		}
		if (!active.isEmpty()) {
			for (Alert alert : active) {
				alert.setDriftRatio(ratio);
				alertRepository.save(alert);
			}
			return;
		}
		Alert alert = new Alert();
		alert.setRuleId(rule.getId());
		alert.setSensorId(key.sensorId());
		alert.setVariableCode(key.variableCode());
		alert.setType(RuleType.MODEL_DRIFT);
		alert.setSeverity(rule.getSeverity() != null ? rule.getSeverity() : Severity.WARNING);
		alert.setSource(EventSource.OBSERVATION);
		alert.setEventTime(latest);
		alert.setThresholdValue(rule.getDriftRatio());
		alert.setDriftRatio(ratio);
		alert.setModelType(key.modelType());
		alert.open(Instant.now());
		Alert saved = alertRepository.save(alert);
		stream.broadcast(saved);
		publisher.publish(saved, ratio);
	}

	private AtomicReference<Double> gauge(Key key) {
		return ratios.computeIfAbsent(key, k -> {
			AtomicReference<Double> value = new AtomicReference<>(Double.NaN);
			Gauge.builder("ecosense.model.drift.ratio", value, AtomicReference::get)
					.description("Rolling residual RMSE divided by the validation sigma of the model")
					.tag("sensor", k.sensorId().toString())
					.tag("variable", k.variableCode())
					.tag("model", k.modelType())
					.register(meterRegistry);
			return value;
		});
	}

	private record Key(UUID sensorId, String variableCode, String modelType) {

		static Key of(ResidualPoint point) {
			return new Key(point.getSensorId(), point.getVariableCode(), point.getModelType());
		}

	}

}
