package ma.emsi.ecosense.alert.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import ma.emsi.ecosense.alert.document.Alert;
import ma.emsi.ecosense.alert.dto.AlertSearchCriteria;

class AlertSearchRepositoryImpl implements AlertSearchRepository {

	private final MongoTemplate mongoTemplate;

	AlertSearchRepositoryImpl(MongoTemplate mongoTemplate) {
		this.mongoTemplate = mongoTemplate;
	}

	@Override
	public List<Alert> search(AlertSearchCriteria criteria, Pageable pageable) {
		Query query = new Query();
		if (criteria.status() != null) {
			query.addCriteria(Criteria.where("status").is(criteria.status()));
		}
		if (criteria.sensorId() != null) {
			query.addCriteria(Criteria.where("sensorId").is(criteria.sensorId()));
		}
		if (criteria.from() != null || criteria.to() != null) {
			Criteria eventTime = Criteria.where("eventTime");
			if (criteria.from() != null) {
				eventTime.gte(criteria.from());
			}
			if (criteria.to() != null) {
				eventTime.lt(criteria.to());
			}
			query.addCriteria(eventTime);
		}
		query.with(Sort.by(Sort.Direction.DESC, "raisedAt")).with(pageable);
		return mongoTemplate.find(query, Alert.class);
	}

}
