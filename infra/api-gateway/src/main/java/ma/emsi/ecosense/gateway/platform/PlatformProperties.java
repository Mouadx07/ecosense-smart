package ma.emsi.ecosense.gateway.platform;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("ecosense.platform")
public record PlatformProperties(@DefaultValue("http://localhost:8500") String consulUrl,
		@DefaultValue("http://localhost:9090") String prometheusUrl,
		@DefaultValue("http://localhost:9411") String zipkinUrl,
		@DefaultValue("http://localhost:8180") String keycloakUrl,
		@DefaultValue("ecosense") String realm,
		@DefaultValue("localhost:9092") String kafkaBootstrap,
		@DefaultValue("2s") Duration timeout) {
}
