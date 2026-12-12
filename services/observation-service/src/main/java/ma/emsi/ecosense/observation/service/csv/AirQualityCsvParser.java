package ma.emsi.ecosense.observation.service.csv;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import ma.emsi.ecosense.observation.entity.DatasetType;

/** UCI Air Quality export: ';' separator, decimal comma, -200 marks a missing value. */
@Component
public class AirQualityCsvParser extends DelimitedCsvParser {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH.mm.ss");
	private static final double MISSING = -200;

	public AirQualityCsvParser() {
		super(';', List.of("Date", "Time"));
	}

	@Override
	public DatasetType dataset() {
		return DatasetType.UCI_AIR_QUALITY;
	}

	@Override
	protected Optional<Instant> timestamp(List<String> cells) {
		// the export ends with rows made only of separators
		if (cells.get(0).isEmpty() && cells.get(1).isEmpty()) {
			return Optional.empty();
		}
		LocalDate date = LocalDate.parse(cells.get(0), DATE);
		LocalTime time = LocalTime.parse(cells.get(1), TIME);
		return Optional.of(date.atTime(time).toInstant(ZoneOffset.UTC));
	}

	@Override
	protected Double value(String cell) {
		if (cell.isEmpty()) {
			return null;
		}
		double value = Double.parseDouble(cell.replace(',', '.'));
		return value == MISSING ? null : value;
	}

}
