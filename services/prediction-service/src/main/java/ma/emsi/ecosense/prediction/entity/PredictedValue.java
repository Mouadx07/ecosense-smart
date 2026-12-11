package ma.emsi.ecosense.prediction.entity;

import java.time.Instant;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "predicted_value")
public class PredictedValue {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "prediction_id", nullable = false)
	private Prediction prediction;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(name = "horizon_hours", nullable = false)
	private int horizonHours;

	@Column(name = "target_time", nullable = false)
	private Instant targetTime;

	@Column(name = "variable_code", nullable = false, length = 16)
	private String variableCode;

	@Column(nullable = false)
	private double value;

	@Column(name = "lower_bound")
	private Double lowerBound;

	@Column(name = "upper_bound")
	private Double upperBound;

	@OneToOne(mappedBy = "predictedValue", fetch = FetchType.LAZY)
	private ForecastEvaluation evaluation;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Prediction getPrediction() {
		return prediction;
	}

	public void setPrediction(Prediction prediction) {
		this.prediction = prediction;
	}

	public int getHorizonHours() {
		return horizonHours;
	}

	public void setHorizonHours(int horizonHours) {
		this.horizonHours = horizonHours;
	}

	public Instant getTargetTime() {
		return targetTime;
	}

	public void setTargetTime(Instant targetTime) {
		this.targetTime = targetTime;
	}

	public String getVariableCode() {
		return variableCode;
	}

	public void setVariableCode(String variableCode) {
		this.variableCode = variableCode;
	}

	public double getValue() {
		return value;
	}

	public void setValue(double value) {
		this.value = value;
	}

	public Double getLowerBound() {
		return lowerBound;
	}

	public void setLowerBound(Double lowerBound) {
		this.lowerBound = lowerBound;
	}

	public Double getUpperBound() {
		return upperBound;
	}

	public void setUpperBound(Double upperBound) {
		this.upperBound = upperBound;
	}

	public ForecastEvaluation getEvaluation() {
		return evaluation;
	}

}
