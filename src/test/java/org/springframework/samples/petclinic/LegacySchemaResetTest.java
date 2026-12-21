package org.springframework.samples.petclinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = "spring.datasource.url=jdbc:tc:mysql:8.4:///vitapet?TC_INITSCRIPT=db/mysql/legacy.sql")
class LegacySchemaResetTest extends MySqlTest {
	@Test
	void replacesEmptyLegacyTablesWithReferenceSchema(@Autowired JdbcTemplate generated) {
		try (var reference = new SingleConnectionDataSource(SqlSchemaTest.REFERENCE_URL, true)) {
			assertThat(DdlParityTest.definitions(generated))
					.isEqualTo(DdlParityTest.definitions(new JdbcTemplate(reference)));
		}
	}
}
