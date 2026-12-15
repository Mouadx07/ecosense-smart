package ma.emsi.ecosense.observation.controller;

import java.security.Principal;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import ma.emsi.ecosense.observation.dto.ImportJobResponse;
import ma.emsi.ecosense.observation.service.ImportService;

@RestController
@RequestMapping("/api/data/import")
public class ImportController {

	private final ImportService importService;

	public ImportController(ImportService importService) {
		this.importService = importService;
	}

	@PreAuthorize("hasRole('ANALYST')")
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.ACCEPTED)
	public ImportJobResponse submit(@RequestPart("file") MultipartFile file, @RequestParam String sensorCode,
			Principal principal) {
		return importService.submit(sensorCode, file, principal == null ? "anonymous" : principal.getName());
	}

	@PreAuthorize("hasRole('ANALYST')")
	@GetMapping("/{jobId}")
	public ImportJobResponse findById(@PathVariable UUID jobId) {
		return importService.findById(jobId);
	}

}
