package ma.emsi.ecosense.alert.service;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.document.AlertStatus;
import ma.emsi.ecosense.alert.dto.AlertResponse;
import ma.emsi.ecosense.alert.dto.AlertSearchCriteria;
import ma.emsi.ecosense.alert.exception.InvalidAlertStateException;
import ma.emsi.ecosense.alert.exception.ResourceNotFoundException;
import ma.emsi.ecosense.alert.mapper.AlertMapper;
import ma.emsi.ecosense.alert.repository.AlertRepository;

@Service
public class AlertService {

	private final AlertRepository alertRepository;

	private final AlertMapper mapper;

	private final AlertStreamService stream;

	public AlertService(AlertRepository alertRepository, AlertMapper mapper, AlertStreamService stream) {
		this.alertRepository = alertRepository;
		this.mapper = mapper;
		this.stream = stream;
	}

	public List<AlertResponse> search(AlertSearchCriteria criteria, int page, int size) {
		if (criteria.from() != null && criteria.to() != null && !criteria.from().isBefore(criteria.to())) {
			throw new IllegalArgumentException("'from' must be before 'to'");
		}
		return alertRepository.search(criteria, PageRequest.of(page, size)).stream()
				.map(mapper::toResponse)
				.toList();
	}

	public AlertResponse findById(String id) {
		return mapper.toResponse(load(id));
	}

	public AlertResponse acknowledge(String id, String user, String comment) {
		Alert alert = load(id);
		if (alert.getStatus() != AlertStatus.OPEN) {
			throw new InvalidAlertStateException(id, alert.getStatus());
		}
		alert.acknowledge(user, comment);
		Alert saved = alertRepository.save(alert);
		stream.broadcast(saved);
		return mapper.toResponse(saved);
	}

	private Alert load(String id) {
		return alertRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Alert", id));
	}

}
