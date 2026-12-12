package ma.emsi.ecosense.prediction.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import ma.emsi.ecosense.prediction.dto.ModelInfo;
import ma.emsi.ecosense.prediction.dto.ModelMetadata;

@Service
public class ModelCatalogService {

	private final InferenceGateway inference;

	public ModelCatalogService(InferenceGateway inference) {
		this.inference = inference;
	}

	public List<ModelInfo> list() {
		return inference.listModels().stream().map(ModelCatalogService::toInfo).toList();
	}

	private static ModelInfo toInfo(ModelMetadata meta) {
		Map<String, Object> card = new LinkedHashMap<>();
		card.put("trained_at", meta.trainedAt());
		card.put("input_rows_required", meta.inputRowsRequired());
		card.put("ffill_limit", meta.ffillLimit());
		card.put("threshold_p90", meta.thresholdP90());
		card.put("tau_regression", meta.tauRegression());
		card.put("tau_probability", meta.tauProbability());
		card.put("residual_sigma_1h", meta.residualSigma1h());
		card.put("conformal_q", meta.conformalQ());
		card.put("test_metrics", meta.testMetrics());
		return new ModelInfo(upper(meta.dataset()), upper(meta.modelType()), meta.version(), meta.variables(),
				meta.windowSize(), meta.horizons(), meta.target(), card);
	}

	private static String upper(String value) {
		return value == null ? null : value.toUpperCase(Locale.ROOT);
	}

}
