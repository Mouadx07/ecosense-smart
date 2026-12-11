package ma.emsi.ecosense.observation.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class SensorVariableId implements Serializable {

	@Column(name = "sensor_id")
	private UUID sensorId;

	@Column(name = "variable_id")
	private UUID variableId;

	protected SensorVariableId() {
	}

	public SensorVariableId(UUID sensorId, UUID variableId) {
		this.sensorId = sensorId;
		this.variableId = variableId;
	}

	public UUID getSensorId() {
		return sensorId;
	}

	public UUID getVariableId() {
		return variableId;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof SensorVariableId other
				&& Objects.equals(sensorId, other.sensorId)
				&& Objects.equals(variableId, other.variableId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(sensorId, variableId);
	}

}
