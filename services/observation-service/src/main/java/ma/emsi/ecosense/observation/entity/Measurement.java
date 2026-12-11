package ma.emsi.ecosense.observation.entity;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * One value of one variable at one instant (TimescaleDB hypertable on {@code time}).
 * Sensor and variable are kept as plain ids so bulk ingestion never loads the parents.
 */
@Entity
@Table(name = "measurement")
@IdClass(MeasurementId.class)
public class Measurement implements Persistable<MeasurementId> {

	@Id
	@Column(nullable = false)
	private Instant time;

	@Id
	@Column(name = "sensor_id", nullable = false)
	private UUID sensorId;

	@Id
	@Column(name = "variable_id", nullable = false)
	private UUID variableId;

	private Double value;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private QualityFlag quality;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private MeasurementSource source;

	@Column(name = "import_job_id")
	private UUID importJobId;

	@Column(name = "ingested_at", nullable = false)
	private Instant ingestedAt;

	// The id is assigned by the caller, so tell Spring Data the row is new and skip the select-before-insert.
	@Transient
	private boolean isNew = true;

	@PrePersist
	void onPersist() {
		if (ingestedAt == null) {
			ingestedAt = Instant.now();
		}
	}

	@PostLoad
	@PostPersist
	void markNotNew() {
		isNew = false;
	}

	@Override
	public MeasurementId getId() {
		return new MeasurementId(time, sensorId, variableId);
	}

	@Override
	public boolean isNew() {
		return isNew;
	}

	public Instant getTime() {
		return time;
	}

	public void setTime(Instant time) {
		this.time = time;
	}

	public UUID getSensorId() {
		return sensorId;
	}

	public void setSensorId(UUID sensorId) {
		this.sensorId = sensorId;
	}

	public UUID getVariableId() {
		return variableId;
	}

	public void setVariableId(UUID variableId) {
		this.variableId = variableId;
	}

	public Double getValue() {
		return value;
	}

	public void setValue(Double value) {
		this.value = value;
	}

	public QualityFlag getQuality() {
		return quality;
	}

	public void setQuality(QualityFlag quality) {
		this.quality = quality;
	}

	public MeasurementSource getSource() {
		return source;
	}

	public void setSource(MeasurementSource source) {
		this.source = source;
	}

	public UUID getImportJobId() {
		return importJobId;
	}

	public void setImportJobId(UUID importJobId) {
		this.importJobId = importJobId;
	}

	public Instant getIngestedAt() {
		return ingestedAt;
	}

	public void setIngestedAt(Instant ingestedAt) {
		this.ingestedAt = ingestedAt;
	}

}
