package ma.emsi.ecosense.observation.service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import ma.emsi.ecosense.observation.dto.MeasurementResponse;
import ma.emsi.ecosense.observation.dto.TrendPoint;
import ma.emsi.ecosense.observation.dto.TrendResponse;
import ma.emsi.ecosense.observation.dto.WindowResponse;
import ma.emsi.ecosense.observation.entity.Measurement;
import ma.emsi.ecosense.observation.entity.MeasurementId;
import ma.emsi.ecosense.observation.entity.QualityFlag;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.entity.SensorVariable;
import ma.emsi.ecosense.observation.entity.Variable;
import ma.emsi.ecosense.observation.exception.ResourceNotFoundException;
import ma.emsi.ecosense.observation.mapper.MeasurementMapper;
import ma.emsi.ecosense.observation.repository.MeasurementRepository;
import ma.emsi.ecosense.observation.repository.SensorRepository;
import ma.emsi.ecosense.observation.repository.SensorVariableRepository;
import ma.emsi.ecosense.observation.repository.VariableRepository;

@Service
@Transactional(readOnly = true)
public class ObservationQueryService {

	private static final Pattern BUCKET = Pattern.compile("(\\d{1,3})([mhdw])");

	private final MeasurementRepository measurementRepository;
	private final SensorRepository sensorRepository;
	private final SensorVariableRepository sensorVariableRepository;
	private final VariableRepository variableRepository;
	private final MeasurementMapper measurementMapper;

	public ObservationQueryService(MeasurementRepository measurementRepository, SensorRepository sensorRepository,
			SensorVariableRepository sensorVariableRepository, VariableRepository variableRepository,
			MeasurementMapper measurementMapper) {
		this.measurementRepository = measurementRepository;
		this.sensorRepository = sensorRepository;
		this.sensorVariableRepository = sensorVariableRepository;
		this.variableRepository = variableRepository;
		this.measurementMapper = measurementMapper;
	}

	/**
	 * A measurement is identified by {@code <sensorId>:<variableCode>:<time>}, i.e. the
	 * fields of its {@link MeasurementResponse}, since the table has a composite key.
	 */
	public MeasurementResponse findById(String id) {
		String[] parts = id.split(":", 3);
		if (parts.length != 3) {
			throw new ResourceNotFoundException("Measurement", id);
		}
		UUID sensorId;
		Instant time;
		try {
			sensorId = UUID.fromString(parts[0]);
			time = Instant.parse(parts[2]);
		}
		catch (RuntimeException e) {
			throw new ResourceNotFoundException("Measurement", id);
		}
		Variable variable = variableRepository.findByCode(parts[1])
				.orElseThrow(() -> new ResourceNotFoundException("Measurement", id));
		return measurementRepository.findById(new MeasurementId(time, sensorId, variable.getId()))
				.map(m -> measurementMapper.toResponse(m, variable.getCode()))
				.orElseThrow(() -> new ResourceNotFoundException("Measurement", id));
	}

	public List<MeasurementResponse> search(UUID sensorId, String variableCode, Instant from, Instant to, int page,
			int size) {
		checkRange(from, to);
		UUID variableId = null;
		if (variableCode != null) {
			Variable variable = variableRepository.findByCode(variableCode).orElse(null);
			if (variable == null) {
				return List.of();
			}
			variableId = variable.getId();
		}
		UUID variableFilter = variableId;
		Specification<Measurement> spec = (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (sensorId != null) {
				predicates.add(cb.equal(root.get("sensorId"), sensorId));
			}
			if (variableFilter != null) {
				predicates.add(cb.equal(root.get("variableId"), variableFilter));
			}
			if (from != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("time"), from));
			}
			if (to != null) {
				predicates.add(cb.lessThan(root.get("time"), to));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		List<Measurement> rows = measurementRepository
				.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Order.desc("time"), Sort.Order.asc("variableId"))))
				.getContent();
		Map<UUID, String> codes = variableRepository.findAll().stream()
				.collect(Collectors.toMap(Variable::getId, Variable::getCode));
		return rows.stream().map(m -> measurementMapper.toResponse(m, codes.get(m.getVariableId()))).toList();
	}

	public TrendResponse trends(UUID sensorId, String variableCode, Instant from, Instant to, String bucket) {
		checkRange(from, to);
		if (from == null || to == null) {
			throw new IllegalArgumentException("from and to are required");
		}
		Duration interval = parseBucket(bucket);
		if (!sensorRepository.existsById(sensorId)) {
			throw new IllegalArgumentException("Unknown sensor " + sensorId);
		}
		Variable variable = variableRepository.findByCode(variableCode)
				.orElseThrow(() -> new IllegalArgumentException("Unknown variable " + variableCode));
		List<TrendPoint> points = measurementRepository
				.findTrend(sensorId, variable.getId(), from, to, interval.toSeconds() + " seconds").stream()
				.map(r -> new TrendPoint(toInstant(r[0]), ((Number) r[1]).doubleValue(),
						((Number) r[2]).doubleValue(), ((Number) r[3]).doubleValue(), ((Number) r[4]).doubleValue()))
				.toList();
		return new TrendResponse(sensorId, variable.getCode(), bucket, points);
	}

	/**
	 * Last {@code size} hourly rows of the sensor, ending at its latest hour. Only on-the-hour
	 * values count; a cell is null when the hour or the value is missing or not VALID.
	 */
	public WindowResponse window(UUID sensorId, int size) {
		Sensor sensor = sensorRepository.findById(sensorId)
				.orElseThrow(() -> new ResourceNotFoundException("Sensor", sensorId));
		String dataset = sensor.getStation().getDataset().name();
		List<SensorVariable> columns = sensorVariableRepository.findByIdSensorIdOrderByPositionAsc(sensorId);
		List<String> variables = columns.stream().map(sv -> sv.getVariable().getCode()).toList();
		Map<UUID, Integer> columnIndex = new HashMap<>();
		for (int i = 0; i < columns.size(); i++) {
			columnIndex.put(columns.get(i).getId().getVariableId(), i);
		}

		Instant last = measurementRepository.findLatestTime(sensorId)
				.orElseGet(Instant::now)
				.truncatedTo(ChronoUnit.HOURS);
		Instant first = last.minus(size - 1L, ChronoUnit.HOURS);
		List<Instant> timestamps = new ArrayList<>(size);
		Map<Instant, Double[]> rows = new HashMap<>();
		for (int i = 0; i < size; i++) {
			Instant t = first.plus(i, ChronoUnit.HOURS);
			timestamps.add(t);
			rows.put(t, new Double[columns.size()]);
		}

		for (Measurement m : measurementRepository.findBySensorBetween(sensorId, first, last)) {
			Double[] row = rows.get(m.getTime());
			Integer col = columnIndex.get(m.getVariableId());
			if (row != null && col != null && m.getQuality() == QualityFlag.VALID) {
				row[col] = m.getValue();
			}
		}

		List<List<Double>> values = timestamps.stream()
				.map(rows::get)
				.map(Arrays::asList)
				.collect(Collectors.toCollection(ArrayList::new));
		long cells = (long) size * columns.size();
		long missing = values.stream().flatMap(List::stream).filter(v -> v == null).count();
		double missingRatio = cells == 0 ? 1.0 : (double) missing / cells;
		return new WindowResponse(sensorId, dataset, variables, timestamps, values, cells > 0 && missing == 0, missingRatio);
	}

	private static void checkRange(Instant from, Instant to) {
		if (from != null && to != null && !from.isBefore(to)) {
			throw new IllegalArgumentException("from must be before to");
		}
	}

	private static Duration parseBucket(String bucket) {
		Matcher m = BUCKET.matcher(bucket);
		if (!m.matches() || Integer.parseInt(m.group(1)) == 0) {
			throw new IllegalArgumentException("Invalid bucket " + bucket + " (expected e.g. 15m, 1h, 1d, 1w)");
		}
		long n = Long.parseLong(m.group(1));
		return switch (m.group(2)) {
			case "m" -> Duration.ofMinutes(n);
			case "h" -> Duration.ofHours(n);
			case "d" -> Duration.ofDays(n);
			default -> Duration.ofDays(7 * n);
		};
	}

	private static Instant toInstant(Object value) {
		return switch (value) {
			case Instant i -> i;
			case OffsetDateTime o -> o.toInstant();
			case Timestamp t -> t.toInstant();
			default -> throw new IllegalStateException("Unexpected bucket type " + value.getClass());
		};
	}

}
