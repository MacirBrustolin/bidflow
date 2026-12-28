package com.sandbox.configserver;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Serve os mesmos arquivos usados pelo Docker Compose e pelo Kubernetes. */
@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "spring.cloud.config.server.native.search-locations=file:../k8s/config-server/config-repo"
)
class ConfigRepoTests {

	@LocalServerPort
	int port;

	@ParameterizedTest
	@ValueSource(strings = {"api-gateway", "auction-service", "bid-service", "notification-service", "payment-service"})
	void everyServiceGetsItsTokenIssuer(String service) throws Exception {
		assertThat(properties(service))
				.contains("spring.security.oauth2.resourceserver.jwt.issuer-uri: http://keycloak.local/realms/bidflow");
	}

	@Test
	void gatewayKnowsTheRoutesOfAllServices() throws Exception {
		assertThat(properties("api-gateway"))
				.contains("Path=/api/auctions/**")
				.contains("Path=/api/orders/**")
				.contains("Path=/api/bids/**")
				.contains("Path=/api/payments/**")
				.contains("Path=/api/notifications/**");
	}

	private String properties(String service) throws IOException, InterruptedException {
		var uri = URI.create("http://localhost:" + port + "/" + service + "-default.properties");
		var response = HttpClient.newHttpClient()
				.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).isEqualTo(200);
		return response.body();
	}

}
