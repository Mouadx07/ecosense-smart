package ma.emsi.ecosense.observation.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "variable")
public class Variable {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false, unique = true, length = 16)
	private String code;

	@Column(nullable = false, length = 100)
	private String label;

	@Column(nullable = false, length = 16)
	private String unit;

	@Column(name = "min_valid")
	private Double minValid;

	@Column(name = "max_valid")
	private Double maxValid;

	@Column(name = "missing_code")
	private Double missingCode;

	/** A missing bound means the range is open on that side. */
	public boolean isInRange(Double value) {
		if (value == null) {
			return false;
		}
		return (minValid == null || value >= minValid) && (maxValid == null || value <= maxValid);
	}

	public boolean isMissing(Double value) {
		return value == null || value.isNaN() || (missingCode != null && value.doubleValue() == missingCode);
	}

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}

	public String getLabel() {
		return label;
	}

	public void setLabel(String label) {
		this.label = label;
	}

	public String getUnit() {
		return unit;
	}

	public void setUnit(String unit) {
		this.unit = unit;
	}

	public Double getMinValid() {
		return minValid;
	}

	public void setMinValid(Double minValid) {
		this.minValid = minValid;
	}

	public Double getMaxValid() {
		return maxValid;
	}

	public void setMaxValid(Double maxValid) {
		this.maxValid = maxValid;
	}

	public Double getMissingCode() {
		return missingCode;
	}

	public void setMissingCode(Double missingCode) {
		this.missingCode = missingCode;
	}

}
