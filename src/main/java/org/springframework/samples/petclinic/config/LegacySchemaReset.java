package org.springframework.samples.petclinic.config;

import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// Temporary migration for the empty development schema. The new FK name disables it on restart.
@Component
@Profile("!aks & !eks")
@ConditionalOnProperty(name = "spring.jpa.hibernate.ddl-auto", havingValue = "update")
class LegacySchemaReset implements HibernatePropertiesCustomizer {
	private static final List<String> TABLES = List.of("medical_records", "appointments", "visits", "vet_specialties",
			"pets", "vets", "owners", "types", "specialties", "users", "hospitals", "hospital_applications");

	private final JdbcTemplate jdbc;

	LegacySchemaReset(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void customize(Map<String, Object> properties) {
		if (!Boolean.TRUE.equals(jdbc.queryForObject("""
				SELECT EXISTS(SELECT 1 FROM information_schema.key_column_usage
					WHERE DATABASE() = 'vitapet' AND table_schema = DATABASE() AND table_name = 'appointments'
					AND constraint_name = 'FKeeih4i61q7xq9esuqp1xi6flp' AND column_name = 'hospital_id'
					AND referenced_table_schema = DATABASE() AND referenced_table_name = 'hospitals'
					AND referenced_column_name = 'id')
				""", Boolean.class))) {
			return;
		}

		var existing = Set.copyOf(jdbc.queryForList("SHOW TABLES", String.class));
		var targets = TABLES.stream().filter(existing::contains).toList();
		for (String table : targets) {
			if (!Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM " + table + ")", Boolean.class))) {
				throw new IllegalStateException("Refusing legacy schema reset: non-empty table " + table);
			}
		}

		// Drop child tables first without assuming the legacy constraint names match the new mappings.
		properties.put("hibernate.hbm2ddl.auto", "create");
		properties.put("hibernate.column_ordering_strategy", "legacy");
		properties.put("jakarta.persistence.schema-generation.drop-source", "script");
		properties.put("jakarta.persistence.schema-generation.drop-script-source",
				new StringReader("DROP TABLE " + String.join(", ", targets) + ";\n"));
	}
}
