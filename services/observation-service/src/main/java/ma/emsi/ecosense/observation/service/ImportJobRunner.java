package ma.emsi.ecosense.observation.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import ma.emsi.ecosense.observation.dto.MeasurementBatchRequest;
import ma.emsi.ecosense.observation.dto.MeasurementBatchResponse;
import ma.emsi.ecosense.observation.entity.ImportJob;
import ma.emsi.ecosense.observation.entity.ImportStatus;
import ma.emsi.ecosense.observation.entity.MeasurementSource;
import ma.emsi.ecosense.observation.repository.ImportJobRepository;
import ma.emsi.ecosense.observation.service.csv.CsvColumn;
import ma.emsi.ecosense.observation.service.csv.CsvDatasetParser;
import ma.emsi.ecosense.observation.service.csv.ParsedRow;

@Component
public class ImportJobRunner {

	private static final Logger log = LoggerFactory.getLogger(ImportJobRunner.class);
	private static final int PROGRESS_INTERVAL = 500;

	private final ImportJobRepository importJobRepository;
	private final ObservationService observationService;

	public ImportJobRunner(ImportJobRepository importJobRepository, ObservationService observationService) {
		this.importJobRepository = importJobRepository;
		this.observationService = observationService;
	}

	/**
	 * Each row goes through the regular ingestion in its own transaction, so a re-imported file only
	 * stores the rows that were not there yet. A malformed row is counted but does not stop the job.
	 */
	@Async
	public void run(UUID jobId, String sensorCode, List<String> variableCodes, CsvDatasetParser parser, Path file) {
		ImportJob job = importJobRepository.findById(jobId).orElseThrow();
		job.setStatus(ImportStatus.RUNNING);
		job.setStartedAt(Instant.now());
		job = importJobRepository.save(job);

		try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			String header = reader.readLine();
			if (header == null) {
				throw new IllegalArgumentException("The file has no header");
			}
			List<CsvColumn> columns = parser.columns(header, variableCodes);
			int total = 0;
			int accepted = 0;
			int flagged = 0;
			String line;
			while ((line = reader.readLine()) != null) {
				Optional<ParsedRow> row;
				try {
					row = parser.parse(line, columns);
				}
				catch (IllegalArgumentException ex) {
					total++;
					log.debug("Import {}: skipped line: {}", jobId, ex.getMessage());
					continue;
				}
				if (row.isEmpty()) {
					continue;
				}
				total++;
				if (!row.get().values().isEmpty()) {
					MeasurementBatchResponse result = observationService.ingest(
							new MeasurementBatchRequest(sensorCode, row.get().timestamp(), row.get().values()),
							MeasurementSource.CSV_IMPORT, jobId);
					if (result.accepted() > 0) {
						accepted++;
					}
					if (result.flagged() > 0) {
						flagged++;
					}
				}
				if (total % PROGRESS_INTERVAL == 0) {
					job = saveCounts(job, total, accepted, flagged);
				}
			}
			job = saveCounts(job, total, accepted, flagged);
			job.setStatus(ImportStatus.DONE);
		}
		catch (IOException | RuntimeException ex) {
			log.warn("Import {} failed: {}", jobId, ex.getMessage());
			job.setStatus(ImportStatus.FAILED);
		}
		finally {
			job.setFinishedAt(Instant.now());
			importJobRepository.save(job);
			deleteQuietly(file);
		}
	}

	private ImportJob saveCounts(ImportJob job, int total, int accepted, int flagged) {
		job.setTotalRows(total);
		job.setAcceptedRows(accepted);
		job.setFlaggedRows(flagged);
		return importJobRepository.save(job);
	}

	private static void deleteQuietly(Path file) {
		try {
			Files.deleteIfExists(file);
		}
		catch (IOException ex) {
			log.warn("Cannot delete temporary file {}", file);
		}
	}

}
