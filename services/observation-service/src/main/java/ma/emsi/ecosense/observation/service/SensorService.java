package ma.emsi.ecosense.observation.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.emsi.ecosense.observation.dto.SensorDto;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.entity.Station;
import ma.emsi.ecosense.observation.entity.Variable;
import ma.emsi.ecosense.observation.exception.ResourceConflictException;
import ma.emsi.ecosense.observation.exception.ResourceNotFoundException;
import ma.emsi.ecosense.observation.mapper.SensorMapper;
import ma.emsi.ecosense.observation.repository.SensorRepository;
import ma.emsi.ecosense.observation.repository.StationRepository;
import ma.emsi.ecosense.observation.repository.VariableRepository;

@Service
@Transactional(readOnly = true)
public class SensorService {

	private final SensorRepository sensors;
	private final StationRepository stations;
	private final VariableRepository variables;
	private final SensorMapper mapper;

	public SensorService(SensorRepository sensors, StationRepository stations, VariableRepository variables,
			SensorMapper mapper) {
		this.sensors = sensors;
		this.stations = stations;
		this.variables = variables;
		this.mapper = mapper;
	}

	public List<SensorDto> findAll() {
		return mapper.toDtos(sensors.findAllByOrderByCodeAsc());
	}

	@Transactional
	public SensorDto create(SensorDto dto) {
		if (sensors.existsByCode(dto.code())) {
			throw new ResourceConflictException("Sensor code already exists: " + dto.code());
		}
		List<Variable> ordered = resolveVariables(dto.variableCodes());
		Sensor sensor = new Sensor();
		apply(dto, sensor);
		sensors.save(sensor);
		addVariables(sensor, ordered);
		return mapper.toDto(sensor);
	}

	@Transactional
	public SensorDto update(UUID id, SensorDto dto) {
		Sensor sensor = sensors.findById(id).orElseThrow(() -> new ResourceNotFoundException("Sensor", id));
		if (sensors.existsByCodeAndIdNot(dto.code(), id)) {
			throw new ResourceConflictException("Sensor code already exists: " + dto.code());
		}
		List<Variable> ordered = resolveVariables(dto.variableCodes());
		apply(dto, sensor);
		List<String> current = sensor.getVariables().stream().map(sv -> sv.getVariable().getCode()).toList();
		if (!current.equals(dto.variableCodes())) {
			// Hibernate flushes inserts before deletes, which would hit the (sensor, position) unique key.
			sensor.getVariables().clear();
			sensors.flush();
			addVariables(sensor, ordered);
		}
		return mapper.toDto(sensor);
	}

	private void apply(SensorDto dto, Sensor sensor) {
		Station station = stations.findById(dto.stationId())
				.orElseThrow(() -> new IllegalArgumentException("Unknown station: " + dto.stationId()));
		sensor.setStation(station);
		sensor.setCode(dto.code());
		sensor.setName(dto.name());
		sensor.setStatus(dto.status());
	}

	private void addVariables(Sensor sensor, List<Variable> ordered) {
		for (int position = 0; position < ordered.size(); position++) {
			sensor.addVariable(ordered.get(position), position);
		}
	}

	private List<Variable> resolveVariables(List<String> codes) {
		if (new HashSet<>(codes).size() != codes.size()) {
			throw new IllegalArgumentException("variableCodes contains duplicates");
		}
		Map<String, Variable> byCode = variables.findByCodeIn(codes).stream()
				.collect(Collectors.toMap(Variable::getCode, Function.identity()));
		List<String> unknown = codes.stream().filter(c -> !byCode.containsKey(c)).toList();
		if (!unknown.isEmpty()) {
			throw new IllegalArgumentException("Unknown variables: " + String.join(", ", unknown));
		}
		return codes.stream().map(byCode::get).toList();
	}

}
