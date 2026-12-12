package ma.emsi.ecosense.observation.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.emsi.ecosense.observation.dto.MeasurementBatchRequest;
import ma.emsi.ecosense.observation.dto.MeasurementBatchResponse;
import ma.emsi.ecosense.observation.dto.MeasurementResponse;
import ma.emsi.ecosense.observation.dto.MeasurementValue;
import ma.emsi.ecosense.observation.entity.Measurement;
import ma.emsi.ecosense.observation.entity.MeasurementSource;
import ma.emsi.ecosense.observation.entity.QualityFlag;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.entity.SensorVariable;
import ma.emsi.ecosense.observation.entity.Variable;
import ma.emsi.ecosense.observation.event.MeasurementValueEvent;
import ma.emsi.ecosense.observation.event.ObservationIngestedEvent;
import ma.emsi.ecosense.observation.exception.ResourceNotFoundException;
import ma.emsi.ecosense.observation.mapper.MeasurementMapper;
import ma.emsi.ecosense.observation.repository.MeasurementRepository;
import ma.emsi.ecosense.observation.repository.SensorRepository;

@Service
public class ObservationService {

	private final SensorRepository sensorRepository;
	private final MeasurementRepository measurementRepository;
	private final QualityChecker qualityChecker;
	private final MeasurementMapper measurementMapper;
	private final ApplicationEventPublisher eventPublisher;

	public ObservationService(SensorRepository sensorRepository, MeasurementRepository measurementRepository,
			QualityChecker qualityChecker, MeasurementMapper measurementMapper,
			ApplicationEventPublisher eventPublisher) {
		this.sensorRepository = sensorRepository;
		this.measurementRepository = measurementRepository;
		this.qualityChecker = qualityChecker;
		this.measurementMapper = measurementMapper;
		this.eventPublisher = eventPublisher;
	}

	/**
	 * Stores the values of one sensor at one instant. Values already stored for the same
	 * (sensor, time, variable) are skipped, so a retried batch is a no-op.
	 */
	@Transactional
	public MeasurementBatchResponse ingest(MeasurementBatchRequest batch) {
		return ingest(batch, MeasurementSource.STREAM, null);
	}

	@Transactional
	public MeasurementBatchResponse ingest(MeasurementBatchRequest batch, MeasurementSource source, UUID importJobId) {
		Sensor sensor = sensorRepository.findByCode(batch.sensorCode())
				.orElseThrow(() -> new ResourceNotFoundException("Sensor", batch.sensorCode()));
		Map<String, Variable> variables = sensor.getVariables().stream()
				.map(SensorVariable::getVariable)
				.collect(Collectors.toMap(Variable::getCode, Function.identity()));

		Set<String> seen = new HashSet<>();
		for (MeasurementValue v : batch.values()) {
			if (!variables.containsKey(v.variableCode())) {
				throw new IllegalArgumentException(
						"Variable " + v.variableCode() + " is not measured by sensor " + sensor.getCode());
			}
			if (!seen.add(v.variableCode())) {
				throw new IllegalArgumentException("Duplicate variable in batch: " + v.variableCode());
			}
		}

		Set<UUID> stored = measurementRepository.findVariableIdsBySensorIdAndTime(sensor.getId(), batch.timestamp());
		List<Measurement> toSave = new ArrayList<>();
		List<String> codes = new ArrayList<>();
		for (MeasurementValue v : batch.values()) {
			Variable variable = variables.get(v.variableCode());
			if (stored.contains(variable.getId())) {
				continue;
			}
			QualityFlag quality = qualityChecker.check(v.value(), variable);
			Measurement m = new Measurement();
			m.setSensorId(sensor.getId());
			m.setVariableId(variable.getId());
			m.setTime(batch.timestamp());
			m.setValue(quality == QualityFlag.MISSING ? null : v.value());
			m.setQuality(quality);
			m.setSource(source);
			m.setImportJobId(importJobId);
			toSave.add(m);
			codes.add(variable.getCode());
		}
		measurementRepository.saveAll(toSave);

		List<MeasurementResponse> measurements = new ArrayList<>(toSave.size());
		for (int i = 0; i < toSave.size(); i++) {
			measurements.add(measurementMapper.toResponse(toSave.get(i), codes.get(i)));
		}
		if (!measurements.isEmpty()) {
			List<MeasurementValueEvent> values = measurements.stream()
					.map(m -> new MeasurementValueEvent(m.variableCode(), m.value(), m.quality()))
					.toList();
			eventPublisher.publishEvent(new ObservationIngestedEvent(UUID.randomUUID(), Instant.now(), sensor.getId(),
					sensor.getStation().getCode(), batch.timestamp(), values));
		}
		int flagged = (int) measurements.stream().filter(m -> m.quality() != QualityFlag.VALID).count();
		return new MeasurementBatchResponse(sensor.getId(), batch.timestamp(), measurements.size(), flagged,
				measurements);
	}

}
