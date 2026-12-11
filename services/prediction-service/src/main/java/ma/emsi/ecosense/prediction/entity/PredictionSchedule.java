package ma.emsi.ecosense.prediction.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "prediction_schedule")
public class PredictionSchedule {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "sensor_id", nullable = false)
	private UUID sensorId;

	@Enumerated(EnumType.STRING)
	@Column(name = "model_type", nullable = false, length = 16)
	private ModelType modelType;

	@Column(name = "cron_expression", nullable = false, length = 64)
	private String cronExpression;

	@Column(nullable = false)
	private boolean active = true;

	@Column(name = "created_by", nullable = false, length = 100)
	private String createdBy;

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

	public ModelType getModelType() {
		return modelType;
	}

	public void setModelType(ModelType modelType) {
		this.modelType = modelType;
	}

	public String getCronExpression() {
		return cronExpression;
	}

	public void setCronExpression(String cronExpression) {
		this.cronExpression = cronExpression;
	}

	public boolean isActive() {
		return active;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public String getCreatedBy() {
		return createdBy;
	}

	public void setCreatedBy(String createdBy) {
		this.createdBy = createdBy;
	}

}
