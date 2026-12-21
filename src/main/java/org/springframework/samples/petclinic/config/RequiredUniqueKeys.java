package org.springframework.samples.petclinic.config;

import java.util.TreeSet;
import java.util.Set;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// Hibernate's schema updater can silently skip failed UNIQUE statements even with halt_on_error.
@Component
@ConditionalOnProperty(name = "spring.jpa.hibernate.ddl-auto", havingValue = "update")
class RequiredUniqueKeys implements SmartInitializingSingleton {
	private static final Set<String> REQUIRED = Set.of("users.login_id", "hospitals.application_id",
			"owners.user_id", "vets.user_id", "specialties.name", "types.name", "medical_records.appointment_id");

	private final JdbcTemplate jdbc;

	RequiredUniqueKeys(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void afterSingletonsInstantiated() {
		var missing = new TreeSet<>(REQUIRED);
		missing.removeAll(jdbc.queryForList("""
				SELECT CONCAT(table_name, '.', MAX(column_name))
				FROM information_schema.statistics
				WHERE table_schema = DATABASE() AND non_unique = 0
				GROUP BY table_name, index_name
				HAVING COUNT(*) = 1 AND MAX(sub_part) IS NULL
				""", String.class));
		if (!missing.isEmpty()) {
			throw new IllegalStateException("Missing required unique keys: " + missing);
		}
	}
}
