package ma.emsi.ecosense.observation.service.csv;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import ma.emsi.ecosense.observation.dto.MeasurementValue;

abstract class DelimitedCsvParser implements CsvDatasetParser {

	private final Pattern separator;
	private final List<String> timestampHeaders;

	DelimitedCsvParser(char separator, List<String> timestampHeaders) {
		this.separator = Pattern.compile(Pattern.quote(String.valueOf(separator)));
		this.timestampHeaders = timestampHeaders;
	}

	/** @return empty when the row is not imported */
	protected abstract Optional<Instant> timestamp(List<String> cells);

	/** @return null when the cell holds no usable value */
	protected abstract Double value(String cell);

	@Override
	public List<CsvColumn> columns(String headerLine, Collection<String> variableCodes) {
		List<String> headers = split(headerLine.replace("\uFEFF", ""));
		if (headers.size() <= timestampHeaders.size()
				|| !headers.subList(0, timestampHeaders.size()).equals(timestampHeaders)) {
			throw new IllegalArgumentException("Unexpected header for dataset " + dataset());
		}
		List<CsvColumn> columns = new ArrayList<>();
		for (int i = timestampHeaders.size(); i < headers.size(); i++) {
			String name = baseName(headers.get(i));
			int index = i;
			variableCodes.stream()
					.filter(code -> code.equalsIgnoreCase(name))
					.findFirst()
					.ifPresent(code -> columns.add(new CsvColumn(index, code)));
		}
		if (columns.isEmpty()) {
			throw new IllegalArgumentException("No column of the file matches the sensor variables");
		}
		return columns;
	}

	@Override
	public Optional<ParsedRow> parse(String line, List<CsvColumn> columns) {
		if (line.isBlank()) {
			return Optional.empty();
		}
		List<String> cells = split(line);
		if (cells.size() < timestampHeaders.size()) {
			throw new IllegalArgumentException("Too few columns");
		}
		Optional<Instant> timestamp;
		try {
			timestamp = timestamp(cells.subList(0, timestampHeaders.size()));
		}
		catch (DateTimeException ex) {
			throw new IllegalArgumentException("Invalid timestamp: " + ex.getMessage(), ex);
		}
		if (timestamp.isEmpty()) {
			return Optional.empty();
		}
		List<MeasurementValue> values = new ArrayList<>(columns.size());
		for (CsvColumn column : columns) {
			Double value = column.index() < cells.size() ? value(cells.get(column.index())) : null;
			if (value != null) {
				values.add(new MeasurementValue(column.variableCode(), value));
			}
		}
		return Optional.of(new ParsedRow(timestamp.get(), values));
	}

	private List<String> split(String line) {
		return Arrays.stream(separator.split(line, -1))
				.map(String::strip)
				.map(DelimitedCsvParser::unquote)
				.toList();
	}

	private static String unquote(String cell) {
		return cell.length() >= 2 && cell.startsWith("\"") && cell.endsWith("\"")
				? cell.substring(1, cell.length() - 1)
				: cell;
	}

	private static String baseName(String header) {
		int unit = header.indexOf('(');
		return (unit < 0 ? header : header.substring(0, unit)).strip();
	}

}
