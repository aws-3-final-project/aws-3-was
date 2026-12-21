package org.springframework.samples.petclinic;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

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
	void enforcesRoleAndWithdrawalChecks() {
		String sql = "insert into users(login_id,password_hash,role,status) values (?, 'unused', ?, ?)";
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(sql, "orphan", "VET", "ACTIVE"))
				.isInstanceOf(org.springframework.dao.DataAccessException.class)
				.hasStackTraceContaining("chk_users_hospital_role");
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(sql, "no-date", "CUSTOMER", "WITHDRAWN"))
				.isInstanceOf(org.springframework.dao.DataAccessException.class)
				.hasStackTraceContaining("chk_users_withdrawal");
	}
}
