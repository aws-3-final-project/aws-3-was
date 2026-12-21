package org.springframework.samples.petclinic;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"spring.datasource.url=jdbc:tc:mysql:8.4:///vitapet?TC_INITSCRIPT=db/mysql/vitapet.sql",
		"spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
		"vitapet.encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
		"vitapet.phone-key=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
@ActiveProfiles("test")
abstract class MySqlTest {
	static final GenericContainer<?> redis =
			new GenericContainer<>("redis:7.4-alpine")
					.withExposedPorts(6379).withCommand("redis-server", "--notify-keyspace-events", "Egx");

	@DynamicPropertySource
	static void redisProperties(DynamicPropertyRegistry registry) {
		redis.start();
		registry.add("spring.data.redis.host", redis::getHost);
		registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
		registry.add("spring.session.data.redis.namespace", () -> "vitapet:test:session");
	}
}
