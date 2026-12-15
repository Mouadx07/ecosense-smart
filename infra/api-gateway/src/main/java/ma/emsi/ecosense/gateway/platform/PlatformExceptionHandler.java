package ma.emsi.ecosense.gateway.platform;

import java.time.Instant;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ServerWebExchange;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import ma.emsi.ecosense.gateway.platform.dto.ErrorResponse;

@RestControllerAdvice
class PlatformExceptionHandler {

	private final ObjectProvider<Tracer> tracer;

	PlatformExceptionHandler(ObjectProvider<Tracer> tracer) {
		this.tracer = tracer;
	}

	@ExceptionHandler(TraceNotFoundException.class)
	ResponseEntity<ErrorResponse> traceNotFound(TraceNotFoundException ex, ServerWebExchange exchange) {
		HttpStatus status = HttpStatus.NOT_FOUND;
		return ResponseEntity.status(status)
				.body(new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), ex.getMessage(),
						exchange.getRequest().getPath().value(), traceId()));
	}

	private String traceId() {
		Tracer current = tracer.getIfAvailable();
		Span span = current == null ? null : current.currentSpan();
		return span == null ? null : span.context().traceId();
	}

}
