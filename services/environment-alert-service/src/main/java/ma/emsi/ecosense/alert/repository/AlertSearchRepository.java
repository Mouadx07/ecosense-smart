package ma.emsi.ecosense.alert.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.dto.AlertSearchCriteria;

public interface AlertSearchRepository {

	List<Alert> search(AlertSearchCriteria criteria, Pageable pageable);

}
