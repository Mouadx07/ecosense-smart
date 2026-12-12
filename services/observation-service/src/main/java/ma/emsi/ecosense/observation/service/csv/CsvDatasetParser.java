package ma.emsi.ecosense.observation.service.csv;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import ma.emsi.ecosense.observation.entity.DatasetType;

public interface CsvDatasetParser {

	DatasetType dataset();

	/**
	 * Maps the header to the variables of the sensor. A column matches a variable when its name,
	 * without the unit in parentheses, equals the variable code (case ignored).
	 *
	 * @throws IllegalArgumentException if the header does not belong to this dataset
	 */
	List<CsvColumn> columns(String headerLine, Collection<String> variableCodes);

	/**
	 * @return empty when the line is not imported (blank line, or not an hourly row)
	 * @throws IllegalArgumentException if the line is malformed
	 */
	Optional<ParsedRow> parse(String line, List<CsvColumn> columns);

}
