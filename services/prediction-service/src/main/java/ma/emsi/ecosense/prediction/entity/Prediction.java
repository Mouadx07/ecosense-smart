package ma.emsi.ecosense.prediction.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "prediction")
public class Prediction {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "request_id", nullable = false, unique = true)
	private PredictionRequest request;

	@Column(name = "model_version", nullable = false, length = 32)
	private String modelVersion;

	@Column(name = "window_start", nullable = false)
	private Instant windowStart;

	@Column(name = "window_end", nullable = false)
	private Instant windowEnd;

	@Column(name = "latency_ms", nullable = false)
	private double latencyMs;

	@Column(name = "exceedance_probability")
	private Double exceedanceProbability;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@OneToMany(mappedBy = "prediction", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("horizonHours ASC, id ASC")
	private List<PredictedValue> values = new ArrayList<>();

	@PrePersist
	void onCreate() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public void addValue(PredictedValue value) {
		value.setPrediction(this);
		values.add(value);
	}

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public PredictionRequest getRequest() {
		return request;
	}

	public void setRequest(PredictionRequest request) {
		this.request = request;
	}

	public String getModelVersion() {
		return modelVersion;
	}

	public void setModelVersion(String modelVersion) {
		this.modelVersion = modelVersion;
	}

	public Instant getWindowStart() {
		return windowStart;
	}

	public void setWindowStart(Instant windowStart) {
		this.windowStart = windowStart;
	}

	public Instant getWindowEnd() {
		return windowEnd;
	}

	public void setWindowEnd(Instant windowEnd) {
		this.windowEnd = windowEnd;
	}

	public double getLatencyMs() {
		return latencyMs;
	}

	public void setLatencyMs(double latencyMs) {
		this.latencyMs = latencyMs;
	}

	public Double getExceedanceProbability() {
		return exceedanceProbability;
	}

	public void setExceedanceProbability(Double exceedanceProbability) {
		this.exceedanceProbability = exceedanceProbability;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public List<PredictedValue> getValues() {
		return values;
	}

}
