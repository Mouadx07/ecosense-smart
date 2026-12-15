package ma.emsi.ecosense.gateway.platform.dto;

public record ComponentStatus(String name, Kind kind, int port, String store, Status status, String metricLabel,
		String metricValue, Boolean trafficLastMinute) {

	public enum Kind {
		GATEWAY, SERVICE, INFERENCE, BROKER, INFRASTRUCTURE
	}

	public enum Status {
		UP, DOWN, UNKNOWN
	}

}
