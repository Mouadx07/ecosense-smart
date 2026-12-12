package ma.emsi.ecosense.observation.dto;

import java.time.Instant;
import java.util.UUID;

import ma.emsi.ecosense.observation.entity.ImportStatus;

public record ImportJobResponse(
		UUID id,
		String fileName,
		ImportStatus status,
		int totalRows,
		int acceptedRows,
		int flaggedRows,
		Instant startedAt,
		Instant finishedAt) {
}
