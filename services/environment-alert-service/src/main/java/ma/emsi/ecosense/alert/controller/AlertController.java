package ma.emsi.ecosense.alert.controller;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.dto.AcknowledgeRequest;
import ma.emsi.ecosense.alert.dto.AlertResponse;
import ma.emsi.ecosense.alert.dto.AlertSearchCriteria;
import ma.emsi.ecosense.alert.service.AlertService;
import ma.emsi.ecosense.alert.service.AlertStreamService;

@RestController
@RequestMapping("/api/alerts")
@Validated
public class AlertController {

	private final AlertService alertService;

	private final AlertStreamService streamService;

	public AlertController(AlertService alertService, AlertStreamService streamService) {
		this.alertService = alertService;
		this.streamService = streamService;
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping
	public List<AlertResponse> search(@RequestParam(required = false) AlertStatus status,
			@RequestParam(required = false) UUID sensorId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "50") @Min(1) @Max(500) int size) {
		return alertService.search(new AlertSearchCriteria(status, sensorId, from, to), page, size);
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream() {
		return streamService.subscribe();
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping("/{id}")
	public AlertResponse findById(@PathVariable String id) {
		return alertService.findById(id);
	}

	@PreAuthorize("hasRole('ANALYST')")
	@PatchMapping("/{id}/acknowledge")
	public AlertResponse acknowledge(@PathVariable String id, @Valid @RequestBody AcknowledgeRequest request,
			Principal principal) {
		return alertService.acknowledge(id, principal == null ? "anonymous" : principal.getName(),
				request.comment());
	}

}
