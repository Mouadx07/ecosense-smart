package ma.emsi.ecosense.prediction.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.emsi.ecosense.prediction.dto.EvaluationResponse;
import ma.emsi.ecosense.prediction.entity.ForecastEvaluation;
import ma.emsi.ecosense.prediction.entity.PredictedValue;
import ma.emsi.ecosense.prediction.entity.ProcessedEvent;
import ma.emsi.ecosense.prediction.event.ObservationIngestedEvent;
import ma.emsi.ecosense.prediction.event.ObservationIngestedEvent.MeasurementValue;
import ma.emsi.ecosense.prediction.repository.EvaluationStats;
import ma.emsi.ecosense.prediction.repository.ForecastEvaluationRepository;
import ma.emsi.ecosense.prediction.repository.PredictedValueRepository;
import ma.emsi.ecosense.prediction.repository.ProcessedEventRepository;

@Service
public class EvaluationService {

	private static final String VALID = "VALID";

	private final ProcessedEventRepository processedEvents;
	private final PredictedValueRepository predictedValues;
	private final ForecastEvaluationRepository evaluations;

	public EvaluationService(ProcessedEventRepository processedEvents, PredictedValueRepository predictedValues,
			ForecastEvaluationRepository evaluations) {
		this.processedEvents = processedEvents;
		this.predictedValues = predictedValues;
		this.evaluations = evaluations;
	}

	/**
	 * Compares the measured values with every forecast made for the same sensor, variable and hour.
	 * Returns the number of evaluations created; a redelivered event creates none.
	 */
	@Transactional
	public int evaluate(ObservationIngestedEvent event) {
		if (processedEvents.existsById(event.eventId())) {
			return 0;
		}
		processedEvents.save(new ProcessedEvent(event.eventId()));
		if (event.values() == null) {
			return 0;
		}

		int created = 0;
		for (MeasurementValue measured : event.values()) {
			if (!VALID.equals(measured.quality()) || measured.value() == null) {
				continue;
			}
			for (PredictedValue predicted : predictedValues.findUnevaluated(event.sensorId(),
					measured.variableCode(), event.timestamp())) {
				ForecastEvaluation evaluation = new ForecastEvaluation();
				evaluation.setPredictedValue(predicted);
				evaluation.setObservedValue(measured.value());
				evaluation.setAbsoluteError(Math.abs(measured.value() - predicted.getValue()));
				evaluations.save(evaluation);
				created++;
			}
		}
		return created;
	}

	@Transactional(readOnly = true)
	public List<EvaluationResponse> summary() {
		return evaluations.summarize().stream().map(EvaluationService::toResponse).toList();
	}

	private static EvaluationResponse toResponse(EvaluationStats stats) {
		Double coverage = stats.bounded() == null || stats.bounded() == 0
				? null
				: (double) stats.insideInterval() / stats.bounded();
		return new EvaluationResponse(stats.modelType().name(), stats.horizonHours(), stats.variableCode(),
				stats.count(), stats.meanAbsoluteError(), Math.sqrt(stats.meanSquaredError()), coverage);
	}

}
