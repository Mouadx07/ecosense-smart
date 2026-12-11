package ma.emsi.ecosense.observation.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

/**
 * Links a sensor to one of its variables. {@code position} is the column index of the
 * variable in the model input, so it must be unique per sensor.
 */
@Entity
@Table(name = "sensor_variable")
public class SensorVariable {

	@EmbeddedId
	private SensorVariableId id;

	@MapsId("sensorId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "sensor_id")
	private Sensor sensor;

	@MapsId("variableId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "variable_id")
	private Variable variable;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	@Column(nullable = false)
	private int position;

	protected SensorVariable() {
	}

	public SensorVariable(Sensor sensor, Variable variable, int position) {
		this.id = new SensorVariableId(sensor.getId(), variable.getId());
		this.sensor = sensor;
		this.variable = variable;
		this.position = position;
	}

	public SensorVariableId getId() {
		return id;
	}

	public Sensor getSensor() {
		return sensor;
	}

	public Variable getVariable() {
		return variable;
	}

	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

}
