package ma.emsi.ecosense.prediction.client;

import java.util.UUID;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import ma.emsi.ecosense.prediction.dto.WindowResponse;

@FeignClient(name = "observation-service", path = "/api/observations", configuration = ServiceTokenFeignConfig.class)
public interface ObservationClient {

	@GetMapping("/window")
	WindowResponse getWindow(@RequestParam("sensorId") UUID sensorId, @RequestParam("size") int size);

}
