package ma.emsi.ecosense.alert.service;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import ma.emsi.ecosense.alert.dto.ActivityEvent;
import ma.emsi.ecosense.alert.dto.ActivityEvent.Type;
import ma.emsi.ecosense.alert.event.AlertRaisedEvent;
import ma.emsi.ecosense.alert.event.ObservationIngestedEvent;
import ma.emsi.ecosense.alert.event.PredictionCreatedEvent;

@Service
public class ActivityService {

	static final int CAPACITY = 200;

	static final String EVENT_NAME = "activity";

	private static final long EMITTER_TIMEOUT_MS = Duration.ofMinutes(30).toMillis();

	private final Deque<ActivityEvent> recent = new ArrayDeque<>(CAPACITY);

	private final Set<SseEmitter> emitters = new CopyOnWriteArraySet<>();

	private final ObjectProvider<Tracer> tracer;

	private final String observationTopic;

	private final String predictionTopic;

	private final String alertTopic;

	public ActivityService(ObjectProvider<Tracer> tracer,
			@Value("${ecosense.kafka.topics.observation-ingested}") String observationTopic,
			@Value("${ecosense.kafka.topics.prediction-created}") String predictionTopic,
			@Value("${ecosense.kafka.topics.alert-raised}") String alertTopic) {
		this.tracer = tracer;
		this.observationTopic = observationTopic;
		this.predictionTopic = predictionTopic;
		this.alertTopic = alertTopic;
	}

	public void recordObservation(ObservationIngestedEvent event) {
		record(new ActivityEvent(Type.OBSERVATION, event.eventId(), observationTopic, event.occurredAt(),
				event.sensorId(), event.stationCode(), event.values() == null ? 0 : event.values().size(), null,
				null, null, null, null, null, null, null, null, null, currentTraceId()));
	}

	public void recordPrediction(PredictionCreatedEvent event) {
		record(new ActivityEvent(Type.PREDICTION, event.eventId(), predictionTopic, event.occurredAt(),
				event.sensorId(), null, null, event.predictionId(), event.modelType(), event.modelVersion(),
				event.exceedanceProbability(), null, null, null, null, null, null, currentTraceId()));
	}

	public void recordAlert(AlertRaisedEvent event) {
		record(new ActivityEvent(Type.ALERT, event.eventId(), alertTopic, event.occurredAt(), event.sensorId(),
				null, null, null, null, null, null, event.alertId(), event.type(), event.severity(),
				event.variableCode(), event.value(), event.thresholdValue(), currentTraceId()));
	}

	public List<ActivityEvent> recent(int limit) {
		synchronized (recent) {
			return recent.stream().limit(limit).toList();
		}
	}

	public SseEmitter subscribe() {
		SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
		emitters.add(emitter);
		emitter.onCompletion(() -> emitters.remove(emitter));
		emitter.onTimeout(emitter::complete);
		emitter.onError(ex -> emitters.remove(emitter));
		send(emitter, SseEmitter.event().comment("connected"));
		return emitter;
	}

	@Scheduled(fixedRate = 15, timeUnit = TimeUnit.SECONDS)
	public void heartbeat() {
		for (SseEmitter emitter : emitters) {
			send(emitter, SseEmitter.event().comment("heartbeat"));
		}
	}

	void record(ActivityEvent event) {
		synchronized (recent) {
			recent.addFirst(event);
			if (recent.size() > CAPACITY) {
				recent.removeLast();
			}
		}
		for (SseEmitter emitter : emitters) {
			send(emitter, SseEmitter.event().name(EVENT_NAME).id(event.eventId().toString())
					.data(event, MediaType.APPLICATION_JSON));
		}
	}

	private String currentTraceId() {
		Tracer t = tracer.getIfAvailable();
		Span span = t == null ? null : t.currentSpan();
		return span == null ? null : span.context().traceId();
	}

	private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
		try {
			emitter.send(event);
		}
		catch (IOException | IllegalStateException ex) {
			emitters.remove(emitter);
			emitter.completeWithError(ex);
		}
	}

}
