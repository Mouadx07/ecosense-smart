package ma.emsi.ecosense.prediction.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import ma.emsi.ecosense.prediction.dto.ModelMetadata;
import ma.emsi.ecosense.prediction.dto.PredictRequest;
import ma.emsi.ecosense.prediction.dto.PredictResponse;

@FeignClient(name = "ai-inference")
public interface InferenceClient {

	@PostMapping("/predict")
	PredictResponse predict(@RequestBody PredictRequest request);

	@GetMapping("/models")
	List<ModelMetadata> listModels();

	@GetMapping("/models/{dataset}/{modelType}")
	ModelMetadata getModel(@PathVariable("dataset") String dataset, @PathVariable("modelType") String modelType);

}
