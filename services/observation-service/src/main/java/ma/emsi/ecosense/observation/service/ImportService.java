package ma.emsi.ecosense.observation.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import ma.emsi.ecosense.observation.dto.ImportJobResponse;
import ma.emsi.ecosense.observation.entity.DatasetType;
import ma.emsi.ecosense.observation.entity.ImportJob;
import ma.emsi.ecosense.observation.entity.ImportStatus;
import ma.emsi.ecosense.observation.entity.Sensor;
import ma.emsi.ecosense.observation.exception.ResourceNotFoundException;
import ma.emsi.ecosense.observation.mapper.ImportJobMapper;
import ma.emsi.ecosense.observation.repository.ImportJobRepository;
import ma.emsi.ecosense.observation.repository.SensorRepository;
import ma.emsi.ecosense.observation.service.csv.CsvDatasetParser;

@Service
public class ImportService {

	private static final Logger log = LoggerFactory.getLogger(ImportService.class);

	private final SensorRepository sensorRepository;
	private final ImportJobRepository importJobRepository;
	private final ImportJobRunner runner;
	private final ImportJobMapper mapper;
	private final Map<DatasetType, CsvDatasetParser> parsers;

	public ImportService(SensorRepository sensorRepository, ImportJobRepository importJobRepository,
			ImportJobRunner runner, ImportJobMapper mapper, List<CsvDatasetParser> parsers) {
		this.sensorRepository = sensorRepository;
		this.importJobRepository = importJobRepository;
		this.runner = runner;
		this.mapper = mapper;
		this.parsers = parsers.stream().collect(Collectors.toMap(CsvDatasetParser::dataset, Function.identity()));
	}

	/**
	 * Records the job and hands the file to a background worker. The upload is copied to a temporary
	 * file because the multipart content is discarded once the request completes.
	 */
	public ImportJobResponse submit(String sensorCode, MultipartFile file, String user) {
		if (sensorCode == null || sensorCode.isBlank()) {
			throw new IllegalArgumentException("sensorCode is required");
		}
		if (file.isEmpty()) {
			throw new IllegalArgumentException("file is empty");
		}
		Sensor sensor = sensorRepository.findWithVariablesByCode(sensorCode)
				.orElseThrow(() -> new IllegalArgumentException("Unknown sensor " + sensorCode));
		CsvDatasetParser parser = parsers.get(sensor.getStation().getDataset());
		if (parser == null) {
			throw new IllegalArgumentException("No CSV format for dataset " + sensor.getStation().getDataset());
		}
		List<String> variableCodes = sensor.getVariables().stream().map(v -> v.getVariable().getCode()).toList();

		Path copy = copyToTempFile(file);
		try {
			return start(sensorCode, variableCodes, parser, copy, file.getOriginalFilename(), user);
		}
		catch (RuntimeException ex) {
			// the runner deletes the copy, but only once it has started
			deleteQuietly(copy);
			throw ex;
		}
	}

	private ImportJobResponse start(String sensorCode, List<String> variableCodes, CsvDatasetParser parser, Path copy,
			String fileName, String user) {
		ImportJob job = new ImportJob();
		job.setFileName(fileName == null ? "upload.csv" : fileName);
		job.setStatus(ImportStatus.PENDING);
		job.setTotalRows(0);
		job.setAcceptedRows(0);
		job.setFlaggedRows(0);
		job.setCreatedBy(user);
		job = importJobRepository.save(job);
		ImportJobResponse response = mapper.toResponse(job);

		runner.run(job.getId(), sensorCode, variableCodes, parser, copy);
		return response;
	}

	public ImportJobResponse findById(UUID id) {
		return importJobRepository.findById(id)
				.map(mapper::toResponse)
				.orElseThrow(() -> new ResourceNotFoundException("ImportJob", id.toString()));
	}

	private static Path copyToTempFile(MultipartFile file) {
		try {
			Path copy = Files.createTempFile("observation-import-", ".csv");
			file.transferTo(copy);
			return copy;
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Cannot store the uploaded file", ex);
		}
	}

	private static void deleteQuietly(Path file) {
		try {
			Files.deleteIfExists(file);
		}
		catch (IOException ex) {
			log.warn("Cannot delete temporary file {}: {}", file, ex.getMessage());
		}
	}

}
