package ma.emsi.ecosense.observation.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import ma.emsi.ecosense.observation.entity.DatasetType;
import ma.emsi.ecosense.observation.entity.Measurement;
import ma.emsi.ecosense.observation.entity.MeasurementId;
import ma.emsi.ecosense.observation.entity.MeasurementSource;
import ma.emsi.ecosense.observation.entity.QualityFlag;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.entity.SensorStatus;
import ma.emsi.ecosense.observation.entity.SensorVariable;
import ma.emsi.ecosense.observation.entity.Station;
import ma.emsi.ecosense.observation.entity.Variable;

@DataJpaTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class ObservationRepositoryTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer timescale = new PostgreSQLContainer(
			DockerImageName.parse("timescale/timescaledb:2.17.2-pg16").asCompatibleSubstituteFor("postgres"));

	@Autowired
	StationRepository stations;

	@Autowired
	SensorRepository sensors;

	@Autowired
	VariableRepository variables;

	@Autowired
	SensorVariableRepository sensorVariables;

	@Autowired
	MeasurementRepository measurements;

	@Autowired
	TestEntityManager em;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void schemaIsMigratedAndMeasurementIsAHypertable() {
		Integer hypertables = jdbc.queryForObject(
				"SELECT count(*) FROM timescaledb_information.hypertables WHERE hypertable_name = 'measurement'",
				Integer.class);
		assertThat(hypertables).isEqualTo(1);
	}

	@Test
	void persistsSensorWithOrderedVariablesAndMeasurements() {
		Station station = new Station();
		station.setCode("JENA-01");
		station.setName("Jena");
		station.setDataset(DatasetType.JENA_CLIMATE);
		stations.save(station);

		Variable temperature = variable("T", "degC", -50.0, 60.0);
		Variable pressure = variable("p", "mbar", 800.0, 1100.0);

		Sensor sensor = new Sensor();
		sensor.setStation(station);
		sensor.setCode("JENA-S1");
		sensor.setName("Weather mast");
		sensor.setStatus(SensorStatus.ACTIVE);
		sensor.addVariable(pressure, 0);
		sensor.addVariable(temperature, 1);
		sensors.save(sensor);

		Instant time = Instant.parse("2016-01-01T00:00:00Z");
		Measurement m = new Measurement();
		m.setTime(time);
		m.setSensorId(sensor.getId());
		m.setVariableId(temperature.getId());
		m.setValue(-1.5);
		m.setQuality(QualityFlag.VALID);
		m.setSource(MeasurementSource.STREAM);
		measurements.save(m);
		em.flush();
		em.clear();

		assertThat(sensors.findByCode("JENA-S1")).get().satisfies(s -> assertThat(s.isActive()).isTrue());
		assertThat(sensorVariables.findByIdSensorIdOrderByPositionAsc(sensor.getId()))
				.extracting(sv -> sv.getVariable().getCode(), SensorVariable::getPosition)
				.containsExactly(
						tuple("p", 0),
						tuple("T", 1));

		Measurement loaded = measurements.findById(new MeasurementId(time, sensor.getId(), temperature.getId()))
				.orElseThrow();
		assertThat(loaded.getValue()).isEqualTo(-1.5);
		assertThat(loaded.getIngestedAt()).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
	}

	@Test
	void variableRangeAndMissingCode() {
		Variable co = variable("CO", "mg/m3", 0.0, null);
		co.setMissingCode(-200.0);

		assertThat(co.isMissing(-200.0)).isTrue();
		assertThat(co.isMissing(null)).isTrue();
		assertThat(co.isMissing(1.2)).isFalse();
		assertThat(co.isInRange(1.2)).isTrue();
		assertThat(co.isInRange(-0.1)).isFalse();
	}

	private Variable variable(String code, String unit, Double min, Double max) {
		Variable v = new Variable();
		v.setCode(code);
		v.setLabel(code);
		v.setUnit(unit);
		v.setMinValid(min);
		v.setMaxValid(max);
		return variables.save(v);
	}

}
