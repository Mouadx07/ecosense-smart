package ma.emsi.ecosense.prediction.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import ma.emsi.ecosense.prediction.entity.ForecastEvaluation;

public interface ForecastEvaluationRepository extends JpaRepository<ForecastEvaluation, Long> {

	@Query("""
			select new ma.emsi.ecosense.prediction.repository.EvaluationStats(
			    r.modelType, pv.horizonHours, pv.variableCode, count(e), avg(e.absoluteError),
			    avg(e.absoluteError * e.absoluteError),
			    sum(case when pv.lowerBound is not null and pv.upperBound is not null then 1L else 0L end),
			    sum(case when e.observedValue between pv.lowerBound and pv.upperBound then 1L else 0L end))
			from ForecastEvaluation e
			join e.predictedValue pv
			join pv.prediction p
			join p.request r
			group by r.modelType, pv.horizonHours, pv.variableCode
			order by r.modelType, pv.horizonHours, pv.variableCode""")
	List<EvaluationStats> summarize();

}
