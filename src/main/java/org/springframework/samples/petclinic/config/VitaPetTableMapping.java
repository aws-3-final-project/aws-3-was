package org.springframework.samples.petclinic.config;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.integrator.spi.Integrator;

// Hibernate skips ColumnOrderingStrategy for ddl-auto=update, even for new tables.
public class VitaPetTableMapping implements Integrator {
	private static final Map<String, List<String>> COLUMNS = Map.of(
			"hospital_applications", List.of("id", "hospital_name", "address", "phone", "applicant_phone_encrypted",
					"status", "submitted_at"),
			"hospitals", List.of("id", "application_id", "name", "address", "phone"),
			"users", List.of("id", "login_id", "password_hash", "role", "hospital_id", "status", "session_version",
					"created_at", "updated_at", "last_login_at", "deleted_at"),
			"owners", List.of("id", "user_id", "name_encrypted", "phone_encrypted", "phone_hash"),
			"vets", List.of("id", "hospital_id", "user_id", "name"),
			"pets", List.of("id", "owner_id", "type_id", "name", "birth_date"),
			"appointments", List.of("id", "hospital_id", "vet_id", "pet_id", "scheduled_at", "status"),
			"medical_records", List.of("id", "appointment_id", "vet_id", "diagnosis_encrypted",
					"prescription_encrypted", "recorded_at"));

	@Override
	public void integrate(Metadata metadata, BootstrapContext context, SessionFactoryImplementor factory) {
		for (var table : metadata.collectTableMappings()) {
			table.setOptions("DEFAULT CHARSET=utf8mb4");
			var order = COLUMNS.get(table.getName());
			if (order != null) {
				table.reorderColumns(table.getColumns().stream().sorted(Comparator.comparingInt(column -> {
					int index = order.indexOf(column.getName());
					return index < 0 ? order.size() : index;
				})).toList());
			}
		}
	}
}
