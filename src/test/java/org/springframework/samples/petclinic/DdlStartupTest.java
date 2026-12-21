package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.Environment;

class DdlStartupTest extends MySqlTest {
	@Autowired Environment env;

	@Test
	void readOnlyDatabaseStopsStartup() {
		assertThatThrownBy(() -> start("vitapet_readonly", "SET SESSION TRANSACTION READ ONLY"))
				.hasStackTraceContaining(SchemaManagementException.class.getName())
				.hasStackTraceContaining("create table")
				.hasStackTraceContaining("read-only");
	}

	@Test
	void nonUniqueIndexCannotReplaceRequiredUniqueKey() {
		assertThatThrownBy(() -> start("vitapet_nonunique?TC_INITSCRIPT=db/mysql/nonunique.sql", "SELECT 1"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Missing required unique keys: [types.name]");
	}

	@Test
	void refusesToResetNonEmptyLegacyTables() {
		assertThatThrownBy(() -> start("vitapet?useSSL=false&TC_INITSCRIPT=db/mysql/legacy.sql",
				"INSERT IGNORE INTO hospitals (id) VALUES (1)"))
				.hasStackTraceContaining("Refusing legacy schema reset: non-empty table hospitals");
	}

	@Test
	void refusesToResetNonEmptyLegacyVisits() {
		assertThatThrownBy(() -> start("vitapet?TC_INITSCRIPT=db/mysql/legacy.sql&useSSL=false",
				"INSERT IGNORE INTO visits (id) VALUES (1)"))
				.hasStackTraceContaining("Refusing legacy schema reset: non-empty table visits");
	}

	private void start(String database, String initSql) {
		try (var ignored = new SpringApplicationBuilder(PetClinicApplication.class)
				.profiles("test").registerShutdownHook(false).run(
						"--server.port=0",
						"--spring.datasource.url=jdbc:tc:mysql:8.4:///" + database,
						"--spring.datasource.driver-class-name=org.testcontainers.jdbc.ContainerDatabaseDriver",
						"--spring.datasource.hikari.connection-init-sql=" + initSql,
						"--spring.data.redis.host=" + env.getRequiredProperty("spring.data.redis.host"),
						"--spring.data.redis.port=" + env.getRequiredProperty("spring.data.redis.port"),
						"--vitapet.encryption-key=" + env.getRequiredProperty("vitapet.encryption-key"),
						"--vitapet.phone-key=" + env.getRequiredProperty("vitapet.phone-key"))) {
			// Close the context even if the expected startup failure does not occur.
		}
	}
}
