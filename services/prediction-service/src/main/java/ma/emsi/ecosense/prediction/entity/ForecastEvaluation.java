package ma.emsi.ecosense.prediction.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "forecast_evaluation")
public class ForecastEvaluation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "predicted_value_id", nullable = false, unique = true)
	private PredictedValue predictedValue;

	@Column(name = "observed_value", nullable = false)
	private double observedValue;

	@Column(name = "absolute_error", nullable = false)
	private double absoluteError;

	@Column(name = "evaluated_at", nullable = false)
	private Instant evaluatedAt;

	@PrePersist
	void onCreate() {
		if (evaluatedAt == null) {
			evaluatedAt = Instant.now();
		}
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public PredictedValue getPredictedValue() {
		return predictedValue;
	}

	public void setPredictedValue(PredictedValue predictedValue) {
		this.predictedValue = predictedValue;
	}

	public double getObservedValue() {
		return observedValue;
	}

	public void setObservedValue(double observedValue) {
		this.observedValue = observedValue;
	}

	public double getAbsoluteError() {
		return absoluteError;
	}

	public void setAbsoluteError(double absoluteError) {
		this.absoluteError = absoluteError;
	}

	public Instant getEvaluatedAt() {
		return evaluatedAt;
	}

	public void setEvaluatedAt(Instant evaluatedAt) {
		this.evaluatedAt = evaluatedAt;
	}

}
