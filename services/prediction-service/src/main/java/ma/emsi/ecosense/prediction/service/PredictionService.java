package ma.emsi.ecosense.prediction.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import feign.FeignException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import ma.emsi.ecosense.prediction.client.ObservationClient;
import ma.emsi.ecosense.prediction.dto.IntervalDto;
import ma.emsi.ecosense.prediction.dto.ModelMetadata;
import ma.emsi.ecosense.prediction.dto.PredictRequest;
import ma.emsi.ecosense.prediction.dto.PredictResponse;
import ma.emsi.ecosense.prediction.dto.PredictionCreateRequest;
import ma.emsi.ecosense.prediction.dto.PredictionResponse;
import ma.emsi.ecosense.prediction.dto.WindowResponse;
import ma.emsi.ecosense.prediction.entity.DatasetType;
import ma.emsi.ecosense.prediction.entity.PredictedValue;
import ma.emsi.ecosense.prediction.entity.Prediction;
import ma.emsi.ecosense.prediction.entity.PredictionRequest;
import ma.emsi.ecosense.prediction.entity.PredictionSchedule;
import ma.emsi.ecosense.prediction.entity.TriggerType;
import ma.emsi.ecosense.prediction.event.PredictionCreatedEvent;
import ma.emsi.ecosense.prediction.exception.InferenceUnavailableException;
import ma.emsi.ecosense.prediction.exception.InsufficientDataException;
import ma.emsi.ecosense.prediction.exception.ResourceNotFoundException;
import ma.emsi.ecosense.prediction.mapper.PredictionMapper;
import ma.emsi.ecosense.prediction.repository.PredictionRepository;
import ma.emsi.ecosense.prediction.repository.PredictionRequestRepository;

@Service
public class PredictionService {

	static final double MAX_MISSING_RATIO = 0.30;
	private static final Set<Integer> SUPPORTED_HORIZONS = Set.of(1, 6, 24);

	private final PredictionRequestRepository requestRepository;
	private final PredictionRepository predictionRepository;
	private final ObservationClient observationClient;
	private final InferenceGateway inference;
	private final PredictionMapper mapper;
	private final ApplicationEventPublisher events;
	private final TransactionTemplate tx;
	private final MeterRegistry meterRegistry;

	public PredictionService(PredictionRequestRepository requestRepository, PredictionRepository predictionRepository,
			ObservationClient observationClient, InferenceGateway inference, PredictionMapper mapper,
			ApplicationEventPublisher events, TransactionTemplate tx, MeterRegistry meterRegistry) {
		this.requestRepository = requestRepository;
		this.predictionRepository = predictionRepository;
		this.observationClient = observationClient;
		this.inference = inference;
		this.mapper = mapper;
		this.events = events;
		this.tx = tx;
		this.meterRegistry = meterRegistry;
	}

	public PredictionResponse requestPrediction(PredictionCreateRequest dto, String user) {
		return run(dto, user, TriggerType.MANUAL, null);
	}

	public PredictionResponse runSchedule(PredictionSchedule schedule) {
		return run(new PredictionCreateRequest(schedule.getSensorId(), schedule.getModelType(), null),
				schedule.getCreatedBy(), TriggerType.SCHEDULED, schedule);
	}

	private PredictionResponse run(PredictionCreateRequest dto, String user, TriggerType trigger,
			PredictionSchedule schedule) {
		List<Integer> horizons = dto.horizons() == null || dto.horizons().isEmpty()
				? List.of(1, 6, 24)
				: dto.horizons();
		if (!SUPPORTED_HORIZONS.containsAll(horizons)) {
			throw new IllegalArgumentException("horizons must be a subset of [1, 6, 24]");
		}

		// The window size depends on the model, and the model on the sensor's dataset: a one-row
		// window gives the dataset first.
		DatasetType dataset = datasetOf(window(dto.sensorId(), 1));

		PredictionRequest request = new PredictionRequest();
		request.setSensorId(dto.sensorId());
		request.setDataset(dataset);
		request.setModelType(dto.modelType());
		request.setTrigger(trigger);
		request.setSchedule(schedule);
		request.setRequestedBy(user);
		request = requestRepository.save(request);

		String datasetName = dataset.name().toLowerCase(Locale.ROOT);
		String modelName = dto.modelType().name().toLowerCase(Locale.ROOT);
		Timer.Sample sample = Timer.start(meterRegistry);
		String outcome = "failure";
		try {
			ModelMetadata meta = inference.getModel(datasetName, modelName);

			WindowResponse window = window(dto.sensorId(), meta.inputRowsRequired());
			if (window.variables().size() != meta.variables().size()) {
				throw new InsufficientDataException("Capteur non compatible avec le modèle");
			}
			if (window.missingRatio() > MAX_MISSING_RATIO) {
				throw new InsufficientDataException("Données insuffisantes : %.0f %% de valeurs manquantes"
						.formatted(window.missingRatio() * 100));
			}

			PredictResponse result = inference.predict(
					new PredictRequest(datasetName, modelName, window.values(), window.timestamps()));
			UUID requestId = request.getId();
			PredictionResponse response = tx.execute(status -> save(requestId, window, meta, result, horizons));
			outcome = "success";
			return response;
		}
		catch (InsufficientDataException | InferenceUnavailableException | ResourceNotFoundException e) {
			request.fail(e.getMessage());
			requestRepository.save(request);
			throw e;
		}
		catch (RuntimeException e) {
			request.fail("Erreur inattendue");
			requestRepository.save(request);
			throw e;
		}
		finally {
			sample.stop(Timer.builder("ecosense.prediction.latency")
					.description("Window fetch, inference and persistence of one prediction")
					.tag("dataset", datasetName)
					.tag("model", modelName)
					.tag("outcome", outcome)
					.publishPercentileHistogram()
					.register(meterRegistry));
		}
	}

	private PredictionResponse save(UUID requestId, WindowResponse window, ModelMetadata meta,
			PredictResponse result, List<Integer> horizons) {
		PredictionRequest request = requestRepository.findById(requestId)
				.orElseThrow(() -> new ResourceNotFoundException("PredictionRequest", requestId));
		Instant windowEnd = window.timestamps().getLast();

		Prediction prediction = new Prediction();
		prediction.setModelVersion(result.modelVersion() != null ? result.modelVersion() : meta.version());
		prediction.setWindowStart(window.timestamps().getFirst());
		prediction.setWindowEnd(windowEnd);
		prediction.setLatencyMs(result.latencyMs());
		prediction.setExceedanceProbability(result.exceedanceProbability());

		// Columns are matched by position: observation codes and model feature names differ.
		int target = meta.variables().indexOf(meta.target());
		for (int row = 0; row < result.horizons().size(); row++) {
			int horizon = result.horizons().get(row);
			if (!horizons.contains(horizon)) {
				continue;
			}
			IntervalDto interval = result.intervals() == null ? null : result.intervals().stream()
					.filter(i -> i.horizon() == horizon)
					.findFirst()
					.orElse(null);
			List<Double> values = result.values().get(row);
			for (int col = 0; col < values.size(); col++) {
				PredictedValue value = new PredictedValue();
				value.setHorizonHours(horizon);
				value.setTargetTime(windowEnd.plus(horizon, ChronoUnit.HOURS));
				value.setVariableCode(window.variables().get(col));
				value.setValue(values.get(col));
				if (col == target && interval != null) {
					value.setLowerBound(interval.lower());
					value.setUpperBound(interval.upper());
				}
				prediction.addValue(value);
			}
		}

		request.complete(prediction);
		predictionRepository.save(prediction);
		PredictionResponse response = mapper.toResponse(prediction);
		events.publishEvent(new PredictionCreatedEvent(UUID.randomUUID(), Instant.now(), response.id(),
				response.sensorId(), response.modelType(), response.modelVersion(), response.values(),
				response.exceedanceProbability(), meta.residualSigma1h()));
		return response;
	}

	private WindowResponse window(UUID sensorId, int size) {
		try {
			return observationClient.getWindow(sensorId, size);
		}
		catch (FeignException.NotFound e) {
			throw new ResourceNotFoundException("Sensor", sensorId);
		}
	}

	private static DatasetType datasetOf(WindowResponse window) {
		try {
			return DatasetType.valueOf(window.dataset());
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new InsufficientDataException("Jeu de données du capteur inconnu");
		}
	}

}
