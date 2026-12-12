package ma.emsi.ecosense.prediction.service;

import java.util.List;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import ma.emsi.ecosense.prediction.client.InferenceClient;
import ma.emsi.ecosense.prediction.dto.ModelMetadata;
import ma.emsi.ecosense.prediction.dto.PredictRequest;
import ma.emsi.ecosense.prediction.dto.PredictResponse;
import ma.emsi.ecosense.prediction.exception.InferenceUnavailableException;
import ma.emsi.ecosense.prediction.exception.InsufficientDataException;
import ma.emsi.ecosense.prediction.exception.ResourceNotFoundException;

/**
 * Resilient access to ai-inference. Retry wraps the circuit breaker, so the fallback only runs once
 * all attempts failed or the circuit is open.
 */
@Component
public class InferenceGateway {

	static final String INSTANCE = "ai-inference";

	private final InferenceClient client;

	public InferenceGateway(InferenceClient client) {
		this.client = client;
	}

	@Cacheable(cacheNames = "model-metadata", key = "#dataset + '/' + #modelType")
	@Retry(name = INSTANCE, fallbackMethod = "modelFallback")
	@CircuitBreaker(name = INSTANCE)
	public ModelMetadata getModel(String dataset, String modelType) {
		return client.getModel(dataset, modelType);
	}

	@Retry(name = INSTANCE, fallbackMethod = "modelsFallback")
	@CircuitBreaker(name = INSTANCE)
	public List<ModelMetadata> listModels() {
		return client.listModels();
	}

	@Retry(name = INSTANCE, fallbackMethod = "predictFallback")
	@CircuitBreaker(name = INSTANCE)
	public PredictResponse predict(PredictRequest request) {
		return client.predict(request);
	}

	ModelMetadata modelFallback(String dataset, String modelType, Throwable error) {
		if (error instanceof FeignException.NotFound) {
			throw new ResourceNotFoundException("Model", dataset + "/" + modelType);
		}
		throw unavailable(error);
	}

	List<ModelMetadata> modelsFallback(Throwable error) {
		throw unavailable(error);
	}

	PredictResponse predictFallback(PredictRequest request, Throwable error) {
		if (error instanceof FeignException.UnprocessableEntity) {
			throw new InsufficientDataException("Fenêtre refusée par le modèle");
		}
		throw unavailable(error);
	}

	private static RuntimeException unavailable(Throwable error) {
		if (error instanceof FeignException.FeignClientException e && !(e instanceof FeignException.TooManyRequests)) {
			return e;
		}
		return new InferenceUnavailableException("Prévision indisponible", error);
	}

}
