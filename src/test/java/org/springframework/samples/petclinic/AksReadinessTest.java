package org.springframework.samples.petclinic;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

// Use the real AKS Actuator group with controllable indicators, without cloud credentials.
class AksReadinessTest {
	@Import(PrometheusEndpointTest.WebOnly.class)
	static class Indicators {
		final AtomicBoolean db = new AtomicBoolean(true);
		final AtomicBoolean redis = new AtomicBoolean(true);

		@Bean
		HealthIndicator dbHealthIndicator() {
			return () -> db.get() ? Health.up().build() : Health.down().build();
		}

		@Bean
		HealthIndicator redisHealthIndicator() {
			return () -> redis.get() ? Health.up().build() : Health.down().build();
		}
	}

	@Test
	void readinessTracksBothDependencies() throws Exception {
		try (var context = new SpringApplicationBuilder(Indicators.class).profiles("aks").run("--server.port=0");
				var client = HttpClient.newHttpClient()) {
			var indicators = context.getBean(Indicators.class);
			var port = context.getEnvironment().getRequiredProperty("local.server.port");
			var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health/readiness")).build();
			var handler = HttpResponse.BodyHandlers.discarding();
			assertThat(client.send(request, handler).statusCode()).isEqualTo(200);
			for (var available : new AtomicBoolean[]{indicators.db, indicators.redis}) {
				available.set(false);
				assertThat(client.send(request, handler).statusCode()).isEqualTo(503);
				available.set(true);
				assertThat(client.send(request, handler).statusCode()).isEqualTo(200);
			}
		}
	}
}
