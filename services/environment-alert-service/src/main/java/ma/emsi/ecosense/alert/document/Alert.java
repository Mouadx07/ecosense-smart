package ma.emsi.ecosense.alert.document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("alerts")
@CompoundIndex(name = "status_1_raisedAt_-1", def = "{'status': 1, 'raisedAt': -1}")
@CompoundIndex(name = "sensorId_1_eventTime_-1", def = "{'sensorId': 1, 'eventTime': -1}")
public class Alert {

	public static final String SYSTEM = "system";

	@Id
	private String id;

	private String ruleId;

	private UUID sensorId;

	private String variableCode;

	private RuleType type;

	private Severity severity;

	private EventSource source;

	private Instant eventTime;

	private Double observedValue;

	private Double predictedValue;

	private Double thresholdValue;

	private Double residual;

	private Double probability;

	private Double driftRatio;

	private String modelType;

	private AlertStatus status = AlertStatus.OPEN;

	private Instant raisedAt;

	private List<StatusChange> statusHistory = new ArrayList<>();

	public void open(Instant at) {
		changeStatus(AlertStatus.OPEN, SYSTEM, at, null);
		raisedAt = at;
	}

	public void acknowledge(String user) {
		acknowledge(user, null);
	}

	public void acknowledge(String user, String comment) {
		if (status != AlertStatus.OPEN) {
			throw new IllegalStateException("Alert " + id + " is " + status + ", only OPEN alerts can be acknowledged");
		}
		changeStatus(AlertStatus.ACKNOWLEDGED, user, Instant.now(), comment);
	}

	public void resolve(String comment) {
		changeStatus(AlertStatus.RESOLVED, SYSTEM, Instant.now(), comment);
	}

	public boolean isActive() {
		return status == AlertStatus.OPEN || status == AlertStatus.ACKNOWLEDGED;
	}

	private void changeStatus(AlertStatus newStatus, String user, Instant at, String comment) {
		status = newStatus;
		statusHistory.add(new StatusChange(newStatus, user, at, comment));
	}

	public List<StatusChange> getStatusHistory() {
		return Collections.unmodifiableList(statusHistory);
	}

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getRuleId() {
		return ruleId;
	}

	public void setRuleId(String ruleId) {
		this.ruleId = ruleId;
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

	public RuleType getType() {
		return type;
	}

	public void setType(RuleType type) {
		this.type = type;
	}

	public Severity getSeverity() {
		return severity;
	}

	public void setSeverity(Severity severity) {
		this.severity = severity;
	}

	public EventSource getSource() {
		return source;
	}

	public void setSource(EventSource source) {
		this.source = source;
	}

	public Instant getEventTime() {
		return eventTime;
	}

	public void setEventTime(Instant eventTime) {
		this.eventTime = eventTime;
	}

	public Double getObservedValue() {
		return observedValue;
	}

	public void setObservedValue(Double observedValue) {
		this.observedValue = observedValue;
	}

	public Double getPredictedValue() {
		return predictedValue;
	}

	public void setPredictedValue(Double predictedValue) {
		this.predictedValue = predictedValue;
	}

	public Double getThresholdValue() {
		return thresholdValue;
	}

	public void setThresholdValue(Double thresholdValue) {
		this.thresholdValue = thresholdValue;
	}

	public Double getResidual() {
		return residual;
	}

	public void setResidual(Double residual) {
		this.residual = residual;
	}

	public Double getProbability() {
		return probability;
	}

	public void setProbability(Double probability) {
		this.probability = probability;
	}

	public Double getDriftRatio() {
		return driftRatio;
	}

	public void setDriftRatio(Double driftRatio) {
		this.driftRatio = driftRatio;
	}

	public String getModelType() {
		return modelType;
	}

	public void setModelType(String modelType) {
		this.modelType = modelType;
	}

	public AlertStatus getStatus() {
		return status;
	}

	public Instant getRaisedAt() {
		return raisedAt;
	}

}
