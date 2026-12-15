package ma.emsi.ecosense.gateway.platform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import ma.emsi.ecosense.gateway.platform.dto.TraceSpan;
import ma.emsi.ecosense.gateway.platform.dto.TraceSummary;
import tools.jackson.databind.JsonNode;

/**
 * Turns Zipkin v2 traces into the flat, indented list the platform page draws. Spring Security spans are
 * dropped and their children attached to the nearest kept ancestor.
 */
final class TraceFlattener {

	private static final List<String> SECURITY_SPANS = List.of("security filterchain", "authorize ",
			"authenticate ", "secured request");

	private static final String INFERENCE_SERVICE = "ai-inference";

	private TraceFlattener() {
	}

	static Optional<TraceSummary> latestInferenceTrace(JsonNode traces) {
		JsonNode latest = null;
		long latestStart = Long.MIN_VALUE;
		for (JsonNode trace : traces) {
			if (!hasInferenceSpan(trace)) {
				continue;
			}
			long start = start(trace);
			if (start > latestStart) {
				latest = trace;
				latestStart = start;
			}
		}
		return Optional.ofNullable(latest).map(TraceFlattener::flatten);
	}

	static TraceSummary flatten(JsonNode trace) {
		List<JsonNode> spans = new ArrayList<>();
		trace.forEach(spans::add);
		spans.sort(Comparator.comparingLong(span -> span.path("timestamp").asLong()));

		Map<String, JsonNode> byId = new HashMap<>();
		spans.forEach(span -> byId.put(span.path("id").asString(), span));
		Set<String> kept = new HashSet<>();
		spans.stream().filter(span -> !isSecuritySpan(span)).forEach(span -> kept.add(span.path("id").asString()));

		long traceStart = start(trace);
		long traceEnd = traceStart;
		Map<String, Integer> depths = new HashMap<>();
		List<TraceSpan> flat = new ArrayList<>();
		for (JsonNode span : spans) {
			long timestamp = span.path("timestamp").asLong();
			long duration = span.path("duration").asLong();
			traceEnd = Math.max(traceEnd, timestamp + duration);
			String id = span.path("id").asString();
			if (!kept.contains(id)) {
				continue;
			}
			String parent = keptParent(span, byId, kept);
			int depth = parent == null ? 0 : depths.getOrDefault(parent, 0) + 1;
			depths.put(id, depth);
			TraceSpan.Kind kind = kind(span);
			flat.add(new TraceSpan(service(span, kind), operation(span), depth, millis(timestamp - traceStart),
					millis(duration), kind));
		}
		String traceId = spans.isEmpty() ? "" : spans.getFirst().path("traceId").asString();
		return new TraceSummary(traceId, millis(traceEnd - traceStart), flat);
	}

	private static String keptParent(JsonNode span, Map<String, JsonNode> byId, Set<String> kept) {
		Set<String> seen = new HashSet<>();
		String parent = span.path("parentId").asString(null);
		while (parent != null && !kept.contains(parent) && seen.add(parent)) {
			JsonNode parentSpan = byId.get(parent);
			parent = parentSpan == null ? null : parentSpan.path("parentId").asString(null);
		}
		return parent != null && kept.contains(parent) ? parent : null;
	}

	private static boolean hasInferenceSpan(JsonNode trace) {
		for (JsonNode span : trace) {
			if (isInference(span)) {
				return true;
			}
		}
		return false;
	}

	private static long start(JsonNode trace) {
		long start = Long.MAX_VALUE;
		for (JsonNode span : trace) {
			if (span.has("timestamp")) {
				start = Math.min(start, span.path("timestamp").asLong());
			}
		}
		return start == Long.MAX_VALUE ? 0 : start;
	}

	private static boolean isSecuritySpan(JsonNode span) {
		String name = span.path("name").asString("");
		return SECURITY_SPANS.stream().anyMatch(name::startsWith);
	}

	private static boolean isInference(JsonNode span) {
		JsonNode tags = span.path("tags");
		return INFERENCE_SERVICE.equals(span.path("remoteEndpoint").path("serviceName").asString())
				|| "/predict".equals(path(tags.path("http.url").asString("")))
				|| tags.path("clientName").asString("").endsWith("InferenceClient");
	}

	static TraceSpan.Kind kind(JsonNode span) {
		JsonNode tags = span.path("tags");
		String name = span.path("name").asString("");
		String spanKind = span.path("kind").asString("");
		if (isInference(span)) {
			return TraceSpan.Kind.INFERENCE;
		}
		if (tags.has("messaging.system") || "PRODUCER".equals(spanKind) || "CONSUMER".equals(spanKind)) {
			return TraceSpan.Kind.KAFKA;
		}
		if (tags.has("db.system") || tags.has("db.operation") || name.startsWith("jdbc") || name.contains("mongo")
				|| name.startsWith("query") || name.startsWith("connection")) {
			return TraceSpan.Kind.DB;
		}
		if (name.contains("rule") || name.contains("evaluation")) {
			return TraceSpan.Kind.RULE;
		}
		return TraceSpan.Kind.HTTP;
	}

	private static String service(JsonNode span, TraceSpan.Kind kind) {
		// ai-inference reports no spans of its own: show the client call under its name
		if (kind == TraceSpan.Kind.INFERENCE) {
			return INFERENCE_SERVICE;
		}
		return span.path("localEndpoint").path("serviceName").asString("unknown");
	}

	private static String operation(JsonNode span) {
		JsonNode tags = span.path("tags");
		String method = tags.path("http.method").asString(tags.path("method").asString(""));
		String url = tags.path("uri").asString(tags.path("http.url").asString(""));
		if (!method.isEmpty() && !url.isEmpty()) {
			return method + " " + path(url);
		}
		return span.path("name").asString("");
	}

	private static String path(String url) {
		int query = url.indexOf('?');
		return query < 0 ? url : url.substring(0, query);
	}

	private static double millis(long micros) {
		return Math.round(micros / 10.0) / 100.0;
	}

}
