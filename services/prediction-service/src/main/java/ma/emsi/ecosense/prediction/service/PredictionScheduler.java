package ma.emsi.ecosense.prediction.service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.annotation.PreDestroy;
import ma.emsi.ecosense.prediction.entity.PredictionSchedule;
import ma.emsi.ecosense.prediction.repository.PredictionScheduleRepository;

@Component
public class PredictionScheduler {

	private static final Logger log = LoggerFactory.getLogger(PredictionScheduler.class);

	private final TaskScheduler taskScheduler;
	private final PredictionScheduleRepository repository;
	private final PredictionService predictionService;
	private final ObservationRegistry observationRegistry;
	private final Map<UUID, ScheduledFuture<?>> tasks = new HashMap<>();

	public PredictionScheduler(TaskScheduler taskScheduler, PredictionScheduleRepository repository,
			PredictionService predictionService, ObservationRegistry observationRegistry) {
		this.taskScheduler = taskScheduler;
		this.repository = repository;
		this.predictionService = predictionService;
		this.observationRegistry = observationRegistry;
	}

	@EventListener(ApplicationReadyEvent.class)
	public synchronized void refresh() {
		cancelAll();
		for (PredictionSchedule schedule : repository.findByActiveTrue()) {
			tasks.put(schedule.getId(),
					taskScheduler.schedule(() -> run(schedule), new CronTrigger(schedule.getCronExpression())));
		}
		log.info("{} active prediction schedule(s)", tasks.size());
	}

	@PreDestroy
	public synchronized void cancelAll() {
		tasks.values().forEach(task -> task.cancel(false));
		tasks.clear();
	}

	private void run(PredictionSchedule schedule) {
		// one parent span, so the window, inference and event of a scheduled run share a trace
		Observation observation = Observation.createNotStarted("ecosense.prediction.scheduled", observationRegistry)
				.lowCardinalityKeyValue("model", schedule.getModelType().name())
				.highCardinalityKeyValue("schedule", schedule.getId().toString());
		try {
			observation.observe(() -> predictionService.runSchedule(schedule));
		}
		catch (RuntimeException e) {
			log.warn("Scheduled prediction {} failed for sensor {}: {}", schedule.getId(), schedule.getSensorId(),
					e.getMessage());
		}
	}

}
