package ma.emsi.ecosense.observation.service.csv;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import ma.emsi.ecosense.observation.entity.DatasetType;

/** Jena climate export: 10-minute rows, only the rows stamped exactly on the hour are kept. */
@Component
public class JenaClimateCsvParser extends DelimitedCsvParser {

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

	public JenaClimateCsvParser() {
		super(',', List.of("Date Time"));
	}

	@Override
	public DatasetType dataset() {
		return DatasetType.JENA_CLIMATE;
	}

	@Override
	protected Optional<Instant> timestamp(List<String> cells) {
		LocalDateTime time = LocalDateTime.parse(cells.getFirst(), FORMAT);
		if (time.getMinute() != 0 || time.getSecond() != 0) {
			return Optional.empty();
		}
		return Optional.of(time.toInstant(ZoneOffset.UTC));
	}

	@Override
	protected Double value(String cell) {
		return cell.isEmpty() ? null : Double.valueOf(cell);
	}

}
