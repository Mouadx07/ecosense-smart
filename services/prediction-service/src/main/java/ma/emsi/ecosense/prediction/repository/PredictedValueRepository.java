package ma.emsi.ecosense.prediction.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import ma.emsi.ecosense.prediction.entity.PredictedValue;

public interface PredictedValueRepository extends JpaRepository<PredictedValue, Long> {

	@Query("""
			select pv from PredictedValue pv
			join pv.prediction p
			join p.request r
			where r.sensorId = :sensorId
			  and pv.variableCode = :variableCode
			  and pv.targetTime = :targetTime
			  and not exists (select 1 from ForecastEvaluation e where e.predictedValue = pv)""")
	List<PredictedValue> findUnevaluated(UUID sensorId, String variableCode, Instant targetTime);

}
