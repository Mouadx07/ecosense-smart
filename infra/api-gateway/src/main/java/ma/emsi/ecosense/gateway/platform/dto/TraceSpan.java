package ma.emsi.ecosense.gateway.platform.dto;

public record TraceSpan(String service, String operation, int depth, double startMs, double durationMs, Kind kind) {

	public enum Kind {
		HTTP, DB, KAFKA, INFERENCE, RULE
	}

}
