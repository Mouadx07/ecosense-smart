package ma.emsi.ecosense.prediction.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

import ma.emsi.ecosense.prediction.client.InferenceClient;
import ma.emsi.ecosense.prediction.client.ObservationClient;

@Configuration
@EnableFeignClients(clients = { ObservationClient.class, InferenceClient.class })
public class FeignConfig {
}
