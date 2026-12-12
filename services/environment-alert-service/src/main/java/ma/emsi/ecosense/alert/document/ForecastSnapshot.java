package ma.emsi.ecosense.alert.document;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("forecast_snapshots")
@CompoundIndex(name = "sensorId_1_variableCode_1_targetTime_1_horizonHours_1",
		def = "{'sensorId': 1, 'variableCode': 1, 'targetTime': 1, 'horizonHours': 1}", unique = true)
public class ForecastSnapshot {

	@Id
	private String id;

	private UUID predictionId;

	private UUID sensorId;

	private String variableCode;

	@Indexed(name = "targetTime_1", expireAfter = "2d")
	private Instant targetTime;

	private int horizonHours;

	private double predictedValue;

	private Double lowerBound;

	private Double upperBound;

	private Double exceedanceProbability;

	private Double residualSigma1h;

	private String modelType;

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public UUID getPredictionId() {
		return predictionId;
	}

	public void setPredictionId(UUID predictionId) {
		this.predictionId = predictionId;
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

	public Instant getTargetTime() {
		return targetTime;
	}

	public void setTargetTime(Instant targetTime) {
		this.targetTime = targetTime;
	}

	public int getHorizonHours() {
		return horizonHours;
	}

	public void setHorizonHours(int horizonHours) {
		this.horizonHours = horizonHours;
	}

	public double getPredictedValue() {
		return predictedValue;
	}

	public void setPredictedValue(double predictedValue) {
		this.predictedValue = predictedValue;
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

	public Double getExceedanceProbability() {
		return exceedanceProbability;
	}

	public void setExceedanceProbability(Double exceedanceProbability) {
		this.exceedanceProbability = exceedanceProbability;
	}

	public Double getResidualSigma1h() {
		return residualSigma1h;
	}

	public void setResidualSigma1h(Double residualSigma1h) {
		this.residualSigma1h = residualSigma1h;
	}

	public String getModelType() {
		return modelType;
	}

	public void setModelType(String modelType) {
		this.modelType = modelType;
	}

}
