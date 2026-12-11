package ma.emsi.ecosense.prediction.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "prediction_request")
public class PredictionRequest {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "sensor_id", nullable = false)
	private UUID sensorId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private DatasetType dataset;

	@Enumerated(EnumType.STRING)
	@Column(name = "model_type", nullable = false, length = 16)
	private ModelType modelType;

	@Enumerated(EnumType.STRING)
	@Column(name = "trigger_type", nullable = false, length = 16)
	private TriggerType trigger;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "schedule_id")
	private PredictionSchedule schedule;

	@Column(name = "requested_by", nullable = false, length = 100)
	private String requestedBy;

	@Column(name = "requested_at", nullable = false)
	private Instant requestedAt;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private PredictionStatus status = PredictionStatus.PENDING;

	@Column(name = "error_message", columnDefinition = "text")
	private String errorMessage;

	@OneToOne(mappedBy = "request", fetch = FetchType.LAZY)
	private Prediction prediction;

	@PrePersist
	void onCreate() {
		if (requestedAt == null) {
			requestedAt = Instant.now();
		}
	}

	public void complete(Prediction p) {
		p.setRequest(this);
		this.prediction = p;
		this.status = PredictionStatus.COMPLETED;
		this.errorMessage = null;
	}

	public void fail(String reason) {
		this.status = PredictionStatus.FAILED;
		this.errorMessage = reason;
	}

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public UUID getSensorId() {
		return sensorId;
	}

	public void setSensorId(UUID sensorId) {
		this.sensorId = sensorId;
	}

	public DatasetType getDataset() {
		return dataset;
	}

	public void setDataset(DatasetType dataset) {
		this.dataset = dataset;
	}

	public ModelType getModelType() {
		return modelType;
	}

	public void setModelType(ModelType modelType) {
		this.modelType = modelType;
	}

	public TriggerType getTrigger() {
		return trigger;
	}

	public void setTrigger(TriggerType trigger) {
		this.trigger = trigger;
	}

	public PredictionSchedule getSchedule() {
		return schedule;
	}

	public void setSchedule(PredictionSchedule schedule) {
		this.schedule = schedule;
	}

	public String getRequestedBy() {
		return requestedBy;
	}

	public void setRequestedBy(String requestedBy) {
		this.requestedBy = requestedBy;
	}

	public Instant getRequestedAt() {
		return requestedAt;
	}

	public void setRequestedAt(Instant requestedAt) {
		this.requestedAt = requestedAt;
	}

	public PredictionStatus getStatus() {
		return status;
	}

	public void setStatus(PredictionStatus status) {
		this.status = status;
	}

	public String getErrorMessage() {
		return errorMessage;
	}

	public void setErrorMessage(String errorMessage) {
		this.errorMessage = errorMessage;
	}

	public Prediction getPrediction() {
		return prediction;
	}

}
