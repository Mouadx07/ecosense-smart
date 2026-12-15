package ma.emsi.ecosense.gateway;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.cloud.gateway.config.GlobalCorsProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * The gateway only checks that a valid token is present; roles are enforced by each service.
 * The Authorization header is forwarded downstream unchanged.
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

	private final JsonMapper jsonMapper;

	public SecurityConfig(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Bean
	SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
		ServerAuthenticationEntryPoint unauthorized = (exchange, ex) -> writeError(exchange,
				HttpStatus.UNAUTHORIZED, "Missing or invalid bearer token");
		ServerAccessDeniedHandler forbidden = (exchange, ex) -> writeError(exchange, HttpStatus.FORBIDDEN,
				"Insufficient role for this operation");

		return http
				.csrf(ServerHttpSecurity.CsrfSpec::disable)
				.cors(Customizer.withDefaults())
				.authorizeExchange(exchanges -> exchanges
						.pathMatchers(HttpMethod.OPTIONS).permitAll()
						.pathMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
						.anyExchange().authenticated())
				.oauth2ResourceServer(oauth2 -> oauth2
						.jwt(Customizer.withDefaults())
						.authenticationEntryPoint(unauthorized)
						.accessDeniedHandler(forbidden))
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(unauthorized)
						.accessDeniedHandler(forbidden))
				.build();
	}

	// Lets the security chain answer CORS preflights with the gateway's globalcors settings.
	@Bean
	CorsConfigurationSource corsConfigurationSource(GlobalCorsProperties globalCors) {
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		globalCors.getCorsConfigurations().forEach(source::registerCorsConfiguration);
		return source;
	}

	private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String message) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("timestamp", Instant.now().toString());
		body.put("status", status.value());
		body.put("error", status.getReasonPhrase());
		body.put("message", message);
		body.put("path", exchange.getRequest().getPath().value());
		body.put("traceId", null);

		ServerHttpResponse response = exchange.getResponse();
		response.setStatusCode(status);
		response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
		DataBuffer buffer = response.bufferFactory().wrap(jsonMapper.writeValueAsBytes(body));
		return response.writeWith(Mono.just(buffer));
	}

}
