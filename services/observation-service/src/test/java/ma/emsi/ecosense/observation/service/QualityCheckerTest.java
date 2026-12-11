package ma.emsi.ecosense.observation.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import ma.emsi.ecosense.observation.entity.QualityFlag;
import ma.emsi.ecosense.observation.entity.Variable;

class QualityCheckerTest {

	private final QualityChecker checker = new QualityChecker();

	private static Variable variable(Double min, Double max, Double missingCode) {
		Variable v = new Variable();
		v.setCode("CO");
		v.setMinValid(min);
		v.setMaxValid(max);
		v.setMissingCode(missingCode);
		return v;
	}

	@Test
	void valueInsideRangeIsValid() {
		assertThat(checker.check(2.5, variable(0.0, 20.0, -200.0))).isEqualTo(QualityFlag.VALID);
	}

	@Test
	void boundsAreInclusive() {
		Variable co = variable(0.0, 20.0, -200.0);
		assertThat(checker.check(0.0, co)).isEqualTo(QualityFlag.VALID);
		assertThat(checker.check(20.0, co)).isEqualTo(QualityFlag.VALID);
	}

	@Test
	void valueOutsideRangeIsOutOfRange() {
		Variable co = variable(0.0, 20.0, -200.0);
		assertThat(checker.check(-0.001, co)).isEqualTo(QualityFlag.OUT_OF_RANGE);
		assertThat(checker.check(20.001, co)).isEqualTo(QualityFlag.OUT_OF_RANGE);
		assertThat(checker.check(-199.0, co)).isEqualTo(QualityFlag.OUT_OF_RANGE);
	}

	@Test
	void nullOrMissingCodeIsMissing() {
		Variable co = variable(0.0, 20.0, -200.0);
		assertThat(checker.check(null, co)).isEqualTo(QualityFlag.MISSING);
		assertThat(checker.check(-200.0, co)).isEqualTo(QualityFlag.MISSING);
	}

	@Test
	void nullBoundsAndMissingCodeMeanNoLimit() {
		Variable open = variable(null, null, null);
		assertThat(checker.check(-1e9, open)).isEqualTo(QualityFlag.VALID);
		assertThat(checker.check(1e9, open)).isEqualTo(QualityFlag.VALID);
		assertThat(checker.check(null, open)).isEqualTo(QualityFlag.MISSING);
	}

	@Test
	void singleBoundIsChecked() {
		assertThat(checker.check(-1.0, variable(0.0, null, null))).isEqualTo(QualityFlag.OUT_OF_RANGE);
		assertThat(checker.check(101.0, variable(null, 100.0, null))).isEqualTo(QualityFlag.OUT_OF_RANGE);
	}

}
