package ma.emsi.ecosense.observation.service;

import org.springframework.stereotype.Component;

import ma.emsi.ecosense.observation.entity.QualityFlag;
import ma.emsi.ecosense.observation.entity.Variable;

@Component
public class QualityChecker {

	/** Bounds are inclusive; a null bound means the variable has no limit on that side. */
	public QualityFlag check(Double value, Variable variable) {
		if (value == null || value.equals(variable.getMissingCode())) {
			return QualityFlag.MISSING;
		}
		if ((variable.getMinValid() != null && value < variable.getMinValid())
				|| (variable.getMaxValid() != null && value > variable.getMaxValid())) {
			return QualityFlag.OUT_OF_RANGE;
		}
		return QualityFlag.VALID;
	}

}
