package ma.emsi.ecosense.alert.document;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("alert_rules")
@CompoundIndex(name = "sensorId_1_variableCode_1_enabled_1", def = "{'sensorId': 1, 'variableCode': 1, 'enabled': 1}")
public class AlertRule {

	@Id
	private String id;

	private String name;

	private RuleType type;

	private UUID sensorId;

	private String variableCode;

	private EventSource source;

	private Integer horizonHours;

	private Comparator operator;

	private Double threshold;

	private Double sigmaFactor;

	private Double probabilityMin;

	private Double driftRatio;

	private Integer driftWindowHours;

	private Severity severity;

	private boolean enabled = true;

	private String createdBy;

	@CreatedDate
	private Instant createdAt;

	public boolean matches(double value) {
		if (threshold == null || operator == null) {
			return false;
		}
		return switch (operator) {
			case GREATER_THAN -> value > threshold;
			case LESS_THAN -> value < threshold;
		};
	}

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public RuleType getType() {
		return type;
	}

	public void setType(RuleType type) {
		this.type = type;
	}

	public UUID getSensorId() {
		return sensorId;
	}

	public void setSensorId(UUID sensorId) {
		this.sensorId = sensorId;
	}

	public String getVariableCode() {
		return variableCode;
	}

	public void setVariableCode(String variableCode) {
		this.variableCode = variableCode;
	}

	public EventSource getSource() {
		return source;
	}

	public void setSource(EventSource source) {
		this.source = source;
	}

	public Integer getHorizonHours() {
		return horizonHours;
	}

	public void setHorizonHours(Integer horizonHours) {
		this.horizonHours = horizonHours;
	}

	public Comparator getOperator() {
		return operator;
	}

	public void setOperator(Comparator operator) {
		this.operator = operator;
	}

	public Double getThreshold() {
		return threshold;
	}

	public void setThreshold(Double threshold) {
		this.threshold = threshold;
	}

	public Double getSigmaFactor() {
		return sigmaFactor;
	}

	public void setSigmaFactor(Double sigmaFactor) {
		this.sigmaFactor = sigmaFactor;
	}

	public Double getProbabilityMin() {
		return probabilityMin;
	}

	public void setProbabilityMin(Double probabilityMin) {
		this.probabilityMin = probabilityMin;
	}

	public Double getDriftRatio() {
		return driftRatio;
	}

	public void setDriftRatio(Double driftRatio) {
		this.driftRatio = driftRatio;
	}

	public Integer getDriftWindowHours() {
		return driftWindowHours;
	}

	public void setDriftWindowHours(Integer driftWindowHours) {
		this.driftWindowHours = driftWindowHours;
	}

	public Severity getSeverity() {
		return severity;
	}

	public void setSeverity(Severity severity) {
		this.severity = severity;
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(String createdBy) {
		this.createdBy = createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

}
