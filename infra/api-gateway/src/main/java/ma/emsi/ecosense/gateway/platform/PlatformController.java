package ma.emsi.ecosense.gateway.platform;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ma.emsi.ecosense.gateway.platform.dto.PlatformOverview;
import ma.emsi.ecosense.gateway.platform.dto.TraceSummary;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/platform")
public class PlatformController {

	private final PlatformService platformService;

	public PlatformController(PlatformService platformService) {
		this.platformService = platformService;
	}

	@GetMapping("/overview")
	@PreAuthorize("hasRole('ADMIN')")
	public Mono<PlatformOverview> overview() {
		return platformService.overview();
	}

	@GetMapping("/traces/latest")
	@PreAuthorize("hasRole('ADMIN')")
	public Mono<TraceSummary> latestTrace() {
		return platformService.latestTrace();
	}

}
