package org.springframework.samples.petclinic;

import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = "spring.datasource.url=jdbc:tc:mysql:8.4:///vitapet_latin1?TC_INITSCRIPT=db/mysql/latin1.sql")
class DdlParityTest extends MySqlTest {
	@Test
	void generatedTablesMatchReferenceSql(@Autowired JdbcTemplate generated) throws Exception {
		assertThat(generated.queryForObject("""
				SELECT default_character_set_name FROM information_schema.schemata WHERE schema_name = DATABASE()
				""", String.class)).isEqualTo("latin1");
		try (var reference = new SingleConnectionDataSource(SqlSchemaTest.REFERENCE_URL, true)) {
			assertThat(definitions(generated)).isEqualTo(definitions(new JdbcTemplate(reference)));
		}
	}

	private static Map<String, String> definitions(JdbcTemplate db) {
		var result = new TreeMap<String, String>();
		for (String table : db.queryForList("SHOW TABLES", String.class)) {
			String quoted = "`" + table.replace("`", "``") + "`";
			String ddl = db.queryForObject("SHOW CREATE TABLE " + quoted, (rs, row) -> rs.getString(2));
			// Inserts in other tests advance the counter, even after rollback. Keep the column attribute.
			result.put(table, ddl.replaceFirst(" AUTO_INCREMENT=[0-9]+", ""));
		}
		return result;
	}
}
