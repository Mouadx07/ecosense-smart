package ma.emsi.ecosense.alert.service;

import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;

import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.mapper.AlertMapper;

@Service
public class AlertStreamService {

	static final String EVENT_NAME = "alert";

	// Clients (EventSource) reconnect on their own once the emitter times out.
	private static final long EMITTER_TIMEOUT_MS = Duration.ofMinutes(30).toMillis();

	private final Set<SseEmitter> emitters = new CopyOnWriteArraySet<>();

	private final AlertMapper mapper;

	public AlertStreamService(AlertMapper mapper) {
		this.mapper = mapper;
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

	public void broadcast(Alert alert) {
		var response = mapper.toResponse(alert);
		for (SseEmitter emitter : emitters) {
			send(emitter, SseEmitter.event().name(EVENT_NAME).id(alert.getId())
					.data(response, MediaType.APPLICATION_JSON));
		}
	}

	@Scheduled(fixedRate = 15, timeUnit = TimeUnit.SECONDS)
	public void heartbeat() {
		for (SseEmitter emitter : emitters) {
			send(emitter, SseEmitter.event().comment("heartbeat"));
		}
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
