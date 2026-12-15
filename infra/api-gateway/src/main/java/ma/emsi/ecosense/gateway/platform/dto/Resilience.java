package ma.emsi.ecosense.gateway.platform.dto;

public record Resilience(BreakerState aiInferenceBreaker, Long duplicatesIgnored) {

	public enum BreakerState {
		CLOSED, OPEN, HALF_OPEN, UNKNOWN
	}

}
