package ma.emsi.ecosense.alert.document;

import java.time.Instant;

public class StatusChange {

	private AlertStatus status;

	private String changedBy;

	private Instant changedAt;

	private String comment;

	public StatusChange() {
	}

	public StatusChange(AlertStatus status, String changedBy, Instant changedAt, String comment) {
		this.status = status;
		this.changedBy = changedBy;
		this.changedAt = changedAt;
		this.comment = comment;
	}

	public AlertStatus getStatus() {
		return status;
	}

	public void setStatus(AlertStatus status) {
		this.status = status;
	}

	public String getChangedBy() {
		return changedBy;
	}

	public void setChangedBy(String changedBy) {
		this.changedBy = changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}

	public void setChangedAt(Instant changedAt) {
		this.changedAt = changedAt;
	}

	public String getComment() {
		return comment;
	}

	public void setComment(String comment) {
		this.comment = comment;
	}

}
