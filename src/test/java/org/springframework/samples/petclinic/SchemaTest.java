package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.entity.ApplicationStatus;
import org.springframework.samples.petclinic.entity.AppointmentStatus;
import org.springframework.samples.petclinic.entity.UserRole;
import org.springframework.samples.petclinic.entity.UserStatus;
import java.util.Arrays;
import java.util.stream.Collectors;

class SchemaTest extends MySqlTest {
	@Autowired JdbcTemplate jdbc;
	@Autowired WebApplicationContext context;

	@Test
	void noIdentityCannotEnterProtectedRoutes() throws Exception {
		var mvc = MockMvcBuilders.webAppContextSetup(context).build();
		for (String path : new String[]{"admin/dashboard", "customer/pets", "vet/appointments", "hospital/vets"}) {
			mvc.perform(get("/api/" + path).header("X-User-Id", "1").header("X-Role", "ADMIN"))
					.andExpect(status().isUnauthorized());
		}
		mvc.perform(get("/api/owners")).andExpect(status().isNotFound());
		mvc.perform(get("/api/public/hospitals")).andExpect(status().isOk());
		mvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void matchesDdl() {
		org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
				"select count(*) from information_schema.tables where table_schema=database()", Integer.class)).isEqualTo(11);
		org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
				"select count(*) from information_schema.columns where table_schema=database()", Integer.class)).isEqualTo(55);
		org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
				"select count(*) from information_schema.referential_constraints where constraint_schema=database()",
				Integer.class)).isEqualTo(14);
	}

	@Test
	void enumValuesAndOrderMatchJava() {
		assertEnum("users", "role", UserRole.values());
		assertEnum("users", "status", UserStatus.values());
		assertEnum("appointments", "status", AppointmentStatus.values());
		assertEnum("hospital_applications", "status", ApplicationStatus.values());
	}

	private void assertEnum(String table, String column, Enum<?>[] values) {
		String expected = Arrays.stream(values).map(value -> "'" + value.name() + "'")
				.collect(Collectors.joining(",", "enum(", ")"));
		String actual = jdbc.queryForObject("""
				SELECT column_type FROM information_schema.columns
				WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?
				""", String.class, table, column);
		assertThat(actual).as("%s.%s", table, column).isEqualTo(expected);
	}

	@Test
	void enforcesRoleAndWithdrawalChecks() {
		String sql = "insert into users(login_id,password_hash,role,status) values (?, 'unused', ?, ?)";
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(sql, "orphan", "VET", "ACTIVE"))
				.isInstanceOf(org.springframework.dao.DataAccessException.class)
				.hasStackTraceContaining("chk_users_hospital_role");
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(sql, "no-date", "CUSTOMER", "WITHDRAWN"))
				.isInstanceOf(org.springframework.dao.DataAccessException.class)
				.hasStackTraceContaining("chk_users_withdrawal");
	}

	@Test
	@Transactional
	void enforcesOneOwnerPerUserAndOneHospitalPerApplication() {
		jdbc.update("insert into users(login_id,password_hash,role) values ('unique-owner','unused','CUSTOMER')");
		String owner = """
				insert into owners(user_id,name_encrypted,phone_encrypted,phone_hash)
				select id,'name','phone','hash' from users where login_id='unique-owner'
				""";
		jdbc.update(owner);
		assertThatThrownBy(() -> jdbc.update(owner)).isInstanceOf(DuplicateKeyException.class);

		jdbc.update("""
				insert into hospital_applications(hospital_name,address,phone,applicant_phone_encrypted)
				values ('unique-review','Seoul','02','encrypted')
				""");
		String hospital = """
				insert into hospitals(application_id,name,address,phone)
				select id,hospital_name,address,phone from hospital_applications where hospital_name='unique-review'
				""";
		jdbc.update(hospital);
		assertThatThrownBy(() -> jdbc.update(hospital)).isInstanceOf(DuplicateKeyException.class);
	}
}
