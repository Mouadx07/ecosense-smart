package ma.emsi.ecosense.alert.dto;

import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import ma.emsi.ecosense.alert.document.Comparator;
import ma.emsi.ecosense.alert.document.EventSource;
import ma.emsi.ecosense.alert.document.RuleType;
import ma.emsi.ecosense.alert.document.Severity;

public record AlertRuleRequest(
		@NotBlank String name,
		@NotNull RuleType type,
		@NotNull UUID sensorId,
		@NotBlank String variableCode,
		@NotNull EventSource source,
		Integer horizonHours,
		Comparator operator,
		Double threshold,
		Double sigmaFactor,
		@NotNull Severity severity,
		@NotNull Boolean enabled,
		Double probabilityMin,
		Double driftRatio,
		Integer driftWindowHours) {

	private static final Set<Integer> HORIZONS = Set.of(1, 6, 24);

	@AssertTrue(message = "PREDICTION rules need horizonHours 1, 6 or 24")
	public boolean isHorizonValid() {
		if (horizonHours != null) {
			return HORIZONS.contains(horizonHours);
		}
		return source != EventSource.PREDICTION;
	}

	@AssertTrue(message = "THRESHOLD rules need an operator and a threshold")
	public boolean isThresholdRuleValid() {
		return type != RuleType.THRESHOLD || (operator != null && threshold != null);
	}

	@AssertTrue(message = "OUTLIER rules need sigmaFactor > 0")
	public boolean isOutlierRuleValid() {
		return type != RuleType.OUTLIER || (sigmaFactor != null && sigmaFactor > 0);
	}

	@AssertTrue(message = "EARLY_WARNING rules need probabilityMin in (0, 1)")
	public boolean isEarlyWarningRuleValid() {
		return type != RuleType.EARLY_WARNING
				|| (probabilityMin != null && probabilityMin > 0 && probabilityMin < 1);
	}

	@AssertTrue(message = "MODEL_DRIFT rules need driftRatio > 1 and driftWindowHours >= 24")
	public boolean isModelDriftRuleValid() {
		return type != RuleType.MODEL_DRIFT
				|| (driftRatio != null && driftRatio > 1 && driftWindowHours != null && driftWindowHours >= 24);
	}

}
