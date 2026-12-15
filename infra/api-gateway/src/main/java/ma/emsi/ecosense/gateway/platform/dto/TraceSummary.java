package ma.emsi.ecosense.gateway.platform.dto;

import java.util.List;

public record TraceSummary(String traceId, double durationMs, List<TraceSpan> spans) {
}
