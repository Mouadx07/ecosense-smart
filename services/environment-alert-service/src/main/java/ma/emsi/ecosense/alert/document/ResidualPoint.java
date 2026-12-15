package ma.emsi.ecosense.alert.document;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("residual_points")
@CompoundIndex(name = "sensorId_1_variableCode_1_modelType_1_time_-1",
		def = "{'sensorId': 1, 'variableCode': 1, 'modelType': 1, 'time': -1}")
public class ResidualPoint {

	@Id
	private String id;

	private UUID sensorId;

	private String variableCode;

	private String modelType;

	@Indexed(name = "time_1", expireAfter = "30d")
	private Instant time;

	private double residual;

	private Double sigma;

	protected ResidualPoint() {
	}

	public ResidualPoint(UUID sensorId, String variableCode, String modelType, Instant time, double residual,
			Double sigma) {
		this.sensorId = sensorId;
		this.variableCode = variableCode;
		this.modelType = modelType;
		this.time = time;
		this.residual = residual;
		this.sigma = sigma;
	}

	public String getId() {
		return id;
	}

	public UUID getSensorId() {
		return sensorId;
	}

	public String getVariableCode() {
		return variableCode;
	}

	public String getModelType() {
		return modelType;
	}

	public Instant getTime() {
		return time;
	}

	public double getResidual() {
		return residual;
	}

	public Double getSigma() {
		return sigma;
	}

}
