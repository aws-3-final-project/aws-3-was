package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;

// Runs the real application.properties without MySQL or Redis.
class PrometheusEndpointTest {
	@EnableAutoConfiguration(excludeName = {
			"org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
			"org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
			"org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration",
			"org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
			"org.springframework.boot.session.data.redis.autoconfigure.SessionDataRedisAutoConfiguration"
	})
	static class WebOnly {
	}

	@Test
	void exposesOnlyHealthAndPrometheus() throws Exception {
		try (var context = new SpringApplicationBuilder(WebOnly.class).profiles("test").run("--server.port=0")) {
			String base = "http://localhost:" + context.getEnvironment().getProperty("local.server.port") + "/actuator/";

			assertThat(get(base + "health").statusCode()).isEqualTo(200);
			var metrics = get(base + "prometheus");
			assertThat(metrics.statusCode()).isEqualTo(200);
			assertThat(metrics.headers().firstValue("Content-Type").orElse("")).startsWith("text/plain");
			assertThat(metrics.body()).contains("jvm_memory_used_bytes", "http_server_requests_seconds_count");
			assertThat(get(base + "env").statusCode()).isEqualTo(404);
			assertThat(get(base + "metrics").statusCode()).isEqualTo(404);
		}
	}

	private static HttpResponse<String> get(String url) throws Exception {
		return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url)).build(),
				HttpResponse.BodyHandlers.ofString());
	}
}
