package ma.emsi.ecosense.gateway;

import java.util.List;

import org.springframework.http.server.reactive.observation.DefaultServerRequestObservationConvention;
import org.springframework.http.server.reactive.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;

import io.micrometer.common.KeyValue;

/**
 * Routed requests all share the "UNKNOWN" uri in the metrics. The two live connections get their own address,
 * so that their duration can be told apart from the latency of answered requests.
 */
@Component
public class LiveStreamObservationConvention extends DefaultServerRequestObservationConvention {

	public static final String ALERTS_STREAM = "/api/alerts/stream";

	public static final String ACTIVITY_STREAM = "/api/activity/stream";

	private static final List<KeyValue> STREAMS = List.of(KeyValue.of("uri", ALERTS_STREAM),
			KeyValue.of("uri", ACTIVITY_STREAM));

	@Override
	protected KeyValue uri(ServerRequestObservationContext context) {
		if (context.getCarrier() != null) {
			String path = context.getCarrier().getPath().value();
			for (KeyValue stream : STREAMS) {
				if (stream.getValue().equals(path)) {
					return stream;
				}
			}
		}
		return super.uri(context);
	}

}
