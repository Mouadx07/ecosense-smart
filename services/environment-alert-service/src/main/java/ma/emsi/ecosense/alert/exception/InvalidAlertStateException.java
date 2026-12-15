package ma.emsi.ecosense.alert.exception;

import ma.emsi.ecosense.alert.document.AlertStatus;

public class InvalidAlertStateException extends RuntimeException {

	public InvalidAlertStateException(String id, AlertStatus status) {
		super("Alert " + id + " is " + status + ", only OPEN alerts can be acknowledged");
	}

}
