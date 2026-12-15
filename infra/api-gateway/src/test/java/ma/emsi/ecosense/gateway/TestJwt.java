package ma.emsi.ecosense.gateway;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.specification.RequestSpecification;

/**
 * Replaces the Keycloak JWK set in tests: tokens are signed with a key generated per JVM.
 */
@Configuration(proxyBeanMethods = false)
public class TestJwt {

	private static final RSAKey KEY = generateKey();

	@Bean
	ReactiveJwtDecoder jwtDecoder() throws JOSEException {
		return NimbusReactiveJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build();
	}

	public static String token(String... roles) {
		JWTClaimsSet claims = new JWTClaimsSet.Builder()
				.issuer("http://localhost:8180/realms/ecosense")
				.subject("test-" + String.join("-", roles).toLowerCase())
				.issueTime(new Date())
				.expirationTime(Date.from(Instant.now().plusSeconds(3600)))
				.claim("realm_access", Map.of("roles", List.of(roles)))
				.build();
		SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID()).build(),
				claims);
		try {
			jwt.sign(new RSASSASigner(KEY));
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
		return jwt.serialize();
	}

	public static RequestSpecification as(String... roles) {
		return new RequestSpecBuilder().setAuth(RestAssured.oauth2(token(roles))).build();
	}

	private static RSAKey generateKey() {
		try {
			return new RSAKeyGenerator(2048).keyID("test").generate();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
