package ma.emsi.ecosense.alert.controller;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import ma.emsi.ecosense.alert.dto.ActivityEvent;
import ma.emsi.ecosense.alert.service.ActivityService;

@RestController
@RequestMapping("/api/activity")
public class ActivityController {

	private final ActivityService activityService;

	public ActivityController(ActivityService activityService) {
		this.activityService = activityService;
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping("/recent")
	public List<ActivityEvent> recent(@RequestParam(defaultValue = "20") @Min(1) @Max(200) int limit) {
		return activityService.recent(limit);
	}

	@PreAuthorize("hasRole('VIEWER')")
	@GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream() {
		return activityService.subscribe();
	}

}
