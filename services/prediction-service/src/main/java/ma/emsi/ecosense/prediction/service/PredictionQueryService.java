package ma.emsi.ecosense.prediction.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import ma.emsi.ecosense.prediction.dto.PredictionResponse;
import ma.emsi.ecosense.prediction.entity.ModelType;
import ma.emsi.ecosense.prediction.entity.PredictedValue;
import ma.emsi.ecosense.prediction.entity.Prediction;
import ma.emsi.ecosense.prediction.entity.PredictionRequest;
import ma.emsi.ecosense.prediction.exception.ResourceNotFoundException;
import ma.emsi.ecosense.prediction.mapper.PredictionMapper;
import ma.emsi.ecosense.prediction.repository.PredictionRepository;

@Service
@Transactional(readOnly = true)
public class PredictionQueryService {

	private final PredictionRepository predictions;
	private final PredictionMapper mapper;

	public PredictionQueryService(PredictionRepository predictions, PredictionMapper mapper) {
		this.predictions = predictions;
		this.mapper = mapper;
	}

	public PredictionResponse get(String id) {
		UUID uuid;
		try {
			uuid = UUID.fromString(id);
		}
		catch (IllegalArgumentException e) {
			throw new ResourceNotFoundException("Prediction", id);
		}
		return predictions.findById(uuid)
				.map(mapper::toResponse)
				.orElseThrow(() -> new ResourceNotFoundException("Prediction", id));
	}

	public List<PredictionResponse> search(UUID sensorId, ModelType model, Integer horizon, Instant from, Instant to,
			int page, int size) {
		PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		return predictions.findAll(matching(sensorId, model, horizon, from, to), pageable)
				.map(mapper::toResponse)
				.getContent();
	}

	private static Specification<Prediction> matching(UUID sensorId, ModelType model, Integer horizon, Instant from,
			Instant to) {
		return (root, query, cb) -> {
			List<Predicate> filters = new ArrayList<>();
			if (sensorId != null || model != null) {
				Join<Prediction, PredictionRequest> request = root.join("request");
				if (sensorId != null) {
					filters.add(cb.equal(request.get("sensorId"), sensorId));
				}
				if (model != null) {
					filters.add(cb.equal(request.get("modelType"), model));
				}
			}
			if (horizon != null) {
				Subquery<Integer> withHorizon = query.subquery(Integer.class);
				Root<PredictedValue> value = withHorizon.from(PredictedValue.class);
				withHorizon.select(cb.literal(1))
						.where(cb.equal(value.get("prediction"), root), cb.equal(value.get("horizonHours"), horizon));
				filters.add(cb.exists(withHorizon));
			}
			if (from != null) {
				filters.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
			}
			if (to != null) {
				filters.add(cb.lessThan(root.get("createdAt"), to));
			}
			return cb.and(filters.toArray(Predicate[]::new));
		};
	}

}
