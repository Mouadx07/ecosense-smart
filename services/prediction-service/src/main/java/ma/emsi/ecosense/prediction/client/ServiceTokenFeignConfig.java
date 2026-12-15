package ma.emsi.ecosense.prediction.client;

import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;

import feign.RequestInterceptor;

/**
 * Feign configuration for calls to secured EcoSense services: each request carries the service
 * account token (role SERVICE). Not a @Configuration on purpose, so it only applies to the clients
 * that reference it.
 */
public class ServiceTokenFeignConfig {

	static final String REGISTRATION_ID = "ecosense-service";

	@Bean
	RequestInterceptor serviceTokenInterceptor(OAuth2AuthorizedClientManager clientManager) {
		OAuth2AuthorizeRequest authorizeRequest = OAuth2AuthorizeRequest.withClientRegistrationId(REGISTRATION_ID)
				.principal("prediction-service")
				.build();
		return template -> {
			OAuth2AuthorizedClient client = clientManager.authorize(authorizeRequest);
			if (client == null) {
				throw new IllegalStateException("No service token for registration " + REGISTRATION_ID);
			}
			template.header(HttpHeaders.AUTHORIZATION, "Bearer " + client.getAccessToken().getTokenValue());
		};
	}

}
