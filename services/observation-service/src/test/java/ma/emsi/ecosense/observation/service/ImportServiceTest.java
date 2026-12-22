package ma.emsi.ecosense.observation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;

import ma.emsi.ecosense.observation.entity.DatasetType;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.entity.Station;
import ma.emsi.ecosense.observation.mapper.ImportJobMapper;
import ma.emsi.ecosense.observation.repository.ImportJobRepository;
import ma.emsi.ecosense.observation.repository.SensorRepository;
import ma.emsi.ecosense.observation.service.csv.CsvDatasetParser;

class ImportServiceTest {

	private final SensorRepository sensorRepository = mock(SensorRepository.class);
	private final ImportJobRepository importJobRepository = mock(ImportJobRepository.class);
	private final CsvDatasetParser parser = mock(CsvDatasetParser.class);

	@Test
	void temporaryCopyIsDeletedWhenTheJobCannotBeRecorded() {
		DatasetType dataset = DatasetType.values()[0];
		Station station = new Station();
		station.setDataset(dataset);
		Sensor sensor = new Sensor();
		sensor.setStation(station);
		when(parser.dataset()).thenReturn(dataset);
		when(sensorRepository.findWithVariablesByCode("AIRQ-01")).thenReturn(Optional.of(sensor));
		when(importJobRepository.save(any())).thenThrow(new DataAccessResourceFailureException("database down"));
		ImportService service = new ImportService(sensorRepository, importJobRepository, mock(ImportJobRunner.class),
				mock(ImportJobMapper.class), List.of(parser));
		AtomicReference<Path> copy = new AtomicReference<>();
		MockMultipartFile file = new MockMultipartFile("file", "data.csv", "text/csv", "a;b\n".getBytes()) {
			@Override
			public void transferTo(Path dest) throws java.io.IOException {
				super.transferTo(dest);
				copy.set(dest);
			}
		};

		assertThatThrownBy(() -> service.submit("AIRQ-01", file, "analyst"))
				.isInstanceOf(DataAccessResourceFailureException.class);
		assertThat(copy.get()).isNotNull();
		assertThat(Files.exists(copy.get())).isFalse();
	}

}
