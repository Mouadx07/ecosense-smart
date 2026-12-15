package ma.emsi.ecosense.gateway.platform;

public class TraceNotFoundException extends RuntimeException {

	public TraceNotFoundException() {
		super("No recent prediction trace reaching ai-inference");
	}

}
