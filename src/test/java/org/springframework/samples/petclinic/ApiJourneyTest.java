package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Function;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.samples.petclinic.entity.UserRole;
import org.springframework.samples.petclinic.security.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

class ApiJourneyTest extends MySqlTest {
	private static final ThreadLocal<CurrentUser> actor = new ThreadLocal<>();
	private static final CurrentUser ADMIN = new CurrentUser(900L, UserRole.ADMIN, null);
	private static final String APPLICATION = """
			{"hospital":{"name":"Happy","address":"Seoul","phone":"02-123"},"applicantPhone":"010-999"}
			""";

	@TestConfiguration
	static class TestIdentity {
		@Bean
		@org.springframework.context.annotation.Primary
		CurrentUserProvider provider() {
			return actor::get;
		}
	}

	@Autowired WebApplicationContext context;
	@Autowired JdbcTemplate jdbc;
	@Autowired FieldCrypto crypto;
	private MockMvc mvc;
	private final ObjectMapper mapper = new ObjectMapper();

	@BeforeEach
	void setup() {
		mvc = MockMvcBuilders.webAppContextSetup(context).build();
		actor.set(ADMIN);
	}

	@AfterEach
	void clear() {
		actor.remove();
	}

	@Test
	void onlyAppointmentsUseSeoulClock(@Autowired Clock appointmentClock, @Autowired ValidatorFactory validators) {
		assertThat(appointmentClock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
		assertThat(validators.getClockProvider().getClock().getZone()).isEqualTo(ZoneId.systemDefault());
	}

	private void assertOutsideBusinessHours(Function<String, RequestBuilder> requestAt) throws Exception {
		for (String time : List.of("08:30", "18:00")) {
			mvc.perform(requestAt.apply(time)).andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.errors[0].field").value("scheduledAt"))
					.andExpect(jsonPath("$.errors[0].code").value("appointment.outsideBusinessHours"));
		}
	}

	private String credentials(String login) {
		return """
				{"loginId":"%s","password":"example-1234"}
				""".formatted(login);
	}

	private long create(String path, String json) throws Exception {
		var response = mvc.perform(post("/api/" + path).contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse();
		return mapper.readTree(response.getContentAsByteArray()).get("id").asLong();
	}

	private String value(String sql, Long id) {
		return jdbc.queryForObject(sql, String.class, id);
	}

	@Test
	void rollsBackFailedApproval() throws Exception {
		long first = create("public/applications", APPLICATION);
		long second = create("public/applications", APPLICATION);
		create("admin/applications/" + first + "/approve", credentials("duplicate"));
		mvc.perform(post("/api/admin/applications/" + second + "/approve")
				.contentType(MediaType.APPLICATION_JSON).content(credentials("duplicate")))
				.andExpect(status().isConflict());
		assertThat(value("select status from hospital_applications where id=?", second)).isEqualTo("PENDING");
		assertThat(value("select count(*) from hospitals where application_id=?", second)).isEqualTo("0");
		mvc.perform(post("/api/admin/applications/" + second + "/reject")).andExpect(status().isNoContent());
	}

	@Test
	void verifiesPasswordAndAccountState() throws Exception {
		long id = create("auth/signup", """
				{"credentials":%s,"name":"customer","phone":"010-123"}
				""".formatted(credentials("password-test")));
		assertThat(value("select password_hash from users where id=?", id)).startsWith("$argon2id$");
		String path = "/api/auth/verify-credentials";
		String input = credentials("password-test");
		mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(input))
				.andExpect(status().isNoContent()).andExpect(header().doesNotExist("Set-Cookie"));
		mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(input.replace("1234", "5678")))
				.andExpect(status().isUnauthorized());
		mvc.perform(patch("/api/admin/accounts/" + id + "/status").contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"SUSPENDED\"}")).andExpect(status().isNoContent());
		mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(input))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void fieldProtection() {
		assertThat(crypto.phoneHash("010-123")).isEqualTo(crypto.phoneHash("010123")).hasSize(32);
		byte[] encrypted = crypto.encrypt("name", "owner");
		assertThat(crypto.encrypt("name", "owner")).isNotEqualTo(encrypted);
		assertThat(crypto.decrypt("name", encrypted)).isEqualTo("owner");
		encrypted[12] ^= 1;
		assertThatThrownBy(() -> crypto.decrypt("name", encrypted)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void onboardToRecord() throws Exception {
		long application = create("public/applications", APPLICATION);
		long hospital = create("admin/applications/" + application + "/approve", credentials("manager"));
		mvc.perform(post("/api/admin/applications/" + application + "/approve")
				.contentType(MediaType.APPLICATION_JSON).content(credentials("another")))
				.andExpect(status().isConflict());
		mvc.perform(get("/api/admin/accounts")).andExpect(status().isOk())
				.andExpect(jsonPath("$[0].passwordHash").doesNotExist());
		mvc.perform(get("/api/admin/applications")).andExpect(jsonPath("$[0].applicantPhone").value("010-999"));
		long type = create("admin/types", "{\"name\":\"dog\"}");
		long specialty = create("admin/specialties", "{\"name\":\"surgery\"}");
		mvc.perform(get("/api/admin/types")).andExpect(jsonPath("$[0].name").value("dog"));
		mvc.perform(get("/api/admin/specialties")).andExpect(jsonPath("$[0].name").value("surgery"));
		CurrentUser manager = new CurrentUser(Long.valueOf(value(
				"select id from users where hospital_id=? and role='HOSPITAL_MANAGER'", hospital)),
				UserRole.HOSPITAL_MANAGER, hospital);
		actor.set(manager);
		mvc.perform(get("/api/hospital/profile")).andExpect(jsonPath("$.id").value(hospital));
		mvc.perform(get("/api/public/hospitals/" + hospital)).andExpect(jsonPath("$.name").value("Happy"));
		mvc.perform(get("/api/public/hospitals/9999999")).andExpect(status().isNotFound());
		long vet = create("hospital/vets", """
				{"credentials":%s,"staff":{"name":"Kim","specialtyIds":[%d]}}
				""".formatted(credentials("vet"), specialty));
		CurrentUser doctor = new CurrentUser(Long.valueOf(value("select user_id from vets where id=?", vet)),
				UserRole.VET, hospital);
		mvc.perform(get("/api/public/hospitals/" + hospital + "/vets"))
				.andExpect(jsonPath("$[0].specialties[0].name").value("surgery"))
				.andExpect(jsonPath("$[0].user").doesNotExist());
		mvc.perform(get("/api/public/hospitals?specialtyId=" + specialty + "&name=Hap"))
				.andExpect(jsonPath("$[0].id").value(hospital));
		mvc.perform(get("/api/public/hospitals?specialtyId=999999")).andExpect(jsonPath("$").isEmpty());
		String vetStatus = "/api/hospital/vets/" + vet + "/status";
		mvc.perform(patch(vetStatus).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/public/hospitals/" + hospital + "/vets")).andExpect(jsonPath("$").isEmpty());
		mvc.perform(patch(vetStatus).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
				.andExpect(status().isNoContent());
		long customer = create("auth/signup", """
				{"credentials":%s,"name":"Park","phone":"010-234"}
				""".formatted(credentials("customer")));
		CurrentUser owner = new CurrentUser(customer, UserRole.CUSTOMER, null);
		actor.set(owner);
		mvc.perform(get("/api/admin/dashboard")).andExpect(status().isForbidden());
		long pet = create("customer/pets", """
				{"name":"Bori","typeId":%d,"birthDate":"2020-01-01"}
				""".formatted(type));
		String booking = """
				{"hospitalId":%d,"petId":%d,"vetId":%d,"scheduledAt":"2099-01-01T09:00:00"}
				""".formatted(hospital, pet, vet);
		String slots = "/api/customer/appointments/available-slots?hospitalId=" + hospital + "&vetId=" + vet
				+ "&petId=" + pet + "&date=2099-01-01";
		mvc.perform(get(slots)).andExpect(jsonPath("$.length()").value(18))
				.andExpect(jsonPath("$[0]").value("2099-01-01T09:00:00"))
				.andExpect(jsonPath("$[17]").value("2099-01-01T17:30:00"));
		assertOutsideBusinessHours(time -> post("/api/customer/appointments")
				.contentType(MediaType.APPLICATION_JSON).content(booking.replace("09:00", time)));
		mvc.perform(get(slots.replace("2099-01-01", "2000-01-01"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].code").value("FutureOrPresent"));
		mvc.perform(post("/api/customer/appointments").contentType(MediaType.APPLICATION_JSON)
				.content(booking.replace("2099-01-01", "2000-01-01"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].code").value("Future"));
		long appointment;
		try (var pool = Executors.newFixedThreadPool(2)) {
			CyclicBarrier start = new CyclicBarrier(2);
			Callable<Integer> reserve = () -> {
				actor.set(owner);
				start.await(10, TimeUnit.SECONDS);
				return mvc.perform(post("/api/customer/appointments").contentType(MediaType.APPLICATION_JSON)
						.content(booking)).andReturn().getResponse().getStatus();
			};
			var results = pool.invokeAll(List.of(reserve, reserve));
			assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(201, 409);
			appointment = Long.parseLong(value("select id from appointments where pet_id=?", pet));
		}
		mvc.perform(post("/api/customer/appointments").contentType(MediaType.APPLICATION_JSON).content(booking))
				.andExpect(status().isConflict());
		mvc.perform(post("/api/customer/appointments").contentType(MediaType.APPLICATION_JSON)
				.content(booking.replace("09:00", "09:15"))).andExpect(status().isBadRequest());
		long cancelled = create("customer/appointments", booking.replace("09:00", "17:30"));
		mvc.perform(post("/api/customer/appointments/" + cancelled + "/cancel")).andExpect(status().isNoContent());
		mvc.perform(get("/api/customer/pets")).andExpect(jsonPath("$[0].name").value("Bori"));
		mvc.perform(get("/api/customer/appointments")).andExpect(jsonPath("$[0].pet.name").value("Bori"));
		mvc.perform(get(slots)).andExpect(jsonPath("$.length()").value(17))
				.andExpect(jsonPath("$[0]").value("2099-01-01T09:30:00"))
				.andExpect(jsonPath("$[16]").value("2099-01-01T17:30:00"));
		mvc.perform(get("/api/customer/appointments")).andExpect(jsonPath("$[0].hospitalName").value("Happy"))
				.andExpect(jsonPath("$[0].vetName").value("Kim"));
		actor.set(new CurrentUser(999L, UserRole.CUSTOMER, null));
		mvc.perform(get(slots)).andExpect(status().isNotFound());
		mvc.perform(get("/api/customer/pets")).andExpect(jsonPath("$").isEmpty());
		mvc.perform(get("/api/customer/appointments")).andExpect(jsonPath("$").isEmpty());
		mvc.perform(post("/api/customer/appointments").contentType(MediaType.APPLICATION_JSON).content(booking))
				.andExpect(status().isNotFound());
		mvc.perform(post("/api/customer/appointments/" + appointment + "/cancel")).andExpect(status().isNotFound());
		String approve = "/api/hospital/appointments/" + appointment + "/approve";
		actor.set(new CurrentUser(998L, UserRole.HOSPITAL_MANAGER, hospital + 100));
		mvc.perform(get("/api/hospital/appointments")).andExpect(jsonPath("$").isEmpty());
		mvc.perform(get("/api/hospital/vets")).andExpect(jsonPath("$").isEmpty());
		mvc.perform(post(approve)).andExpect(status().isNotFound());
		String record = "/api/vet/appointments/" + appointment + "/records";
		actor.set(doctor);
		mvc.perform(get("/api/vet/appointments")).andExpect(jsonPath("$[0].pet.name").value("Bori"));
		assertThat(write(record)).isEqualTo(409);
		actor.set(manager);
		mvc.perform(get("/api/hospital/appointments")).andExpect(jsonPath("$[0].pet.name").value("Bori"));
		mvc.perform(get("/api/hospital/vets")).andExpect(jsonPath("$[0].name").value("Kim"));
		mvc.perform(post(approve)).andExpect(status().isNoContent());
		assertOutsideBusinessHours(time -> patch("/api/hospital/appointments/" + appointment + "/schedule")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"scheduledAt\":\"2099-01-01T" + time + ":00\"}"));
		mvc.perform(patch("/api/hospital/appointments/" + appointment + "/schedule")
				.contentType(MediaType.APPLICATION_JSON).content("{\"scheduledAt\":\"2099-01-01T17:30:00\"}"))
				.andExpect(status().isNoContent());
		assertThat(value("select status from appointments where id=?", appointment)).isEqualTo("REQUESTED");
		mvc.perform(post(approve)).andExpect(status().isNoContent());
		mvc.perform(patch("/api/hospital/appointments/" + appointment + "/schedule")
				.contentType(MediaType.APPLICATION_JSON).content("{\"scheduledAt\":\"2099-01-01T17:30:00\"}"))
				.andExpect(status().isNoContent());
		assertThat(value("select status from appointments where id=?", appointment)).isEqualTo("APPROVED");
		mvc.perform(post("/api/hospital/appointments/" + cancelled + "/approve")).andExpect(status().isConflict());
		actor.set(new CurrentUser(997L, UserRole.VET, hospital));
		mvc.perform(get("/api/vet/appointments")).andExpect(jsonPath("$").isEmpty());
		assertThat(write(record)).isEqualTo(404);
		actor.set(doctor);
		// Simulate an inconsistent prior import and force a real UNIQUE constraint failure.
		jdbc.update("insert into medical_records(appointment_id,vet_id,diagnosis_encrypted) values(?,?,?)",
				appointment, vet, crypto.encrypt("records.diagnosis", "existing"));
		try {
			assertThat(write(record)).isEqualTo(409);
			assertThat(value("select status from appointments where id=?", appointment)).isEqualTo("APPROVED");
		}
		finally {
			jdbc.update("delete from medical_records where appointment_id=?", appointment);
		}
		try (var pool = Executors.newFixedThreadPool(2)) {
			CyclicBarrier start = new CyclicBarrier(2);
			Callable<Integer> submit = () -> {
				actor.set(doctor);
				start.await(10, TimeUnit.SECONDS);
				return write(record);
			};
			var results = pool.invokeAll(List.of(submit, submit));
			assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(201, 409);
		}
		assertThat(value("select status from appointments where id=?", appointment)).isEqualTo("COMPLETED");
		assertThat(value("select count(*) from medical_records where appointment_id=?", appointment)).isEqualTo("1");
		String records = "/api/customer/pets/" + pet + "/records";
		actor.set(new CurrentUser(999L, UserRole.CUSTOMER, null));
		mvc.perform(get(records)).andExpect(status().isNotFound());
		actor.set(manager);
		mvc.perform(get(records)).andExpect(status().isForbidden());
		actor.set(owner);
		mvc.perform(get(records)).andExpect(jsonPath("$[0].hospitalName").value("Happy"))
				.andExpect(jsonPath("$[0].vetName").value("Kim")).andExpect(jsonPath("$[0].diagnosis").value("healthy"))
				.andExpect(jsonPath("$[0].prescription").value("rest"));
		mvc.perform(post("/api/customer/appointments/" + appointment + "/cancel")).andExpect(status().isConflict());
	}

	private int write(String path) throws Exception {
		return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
				.content("{\"diagnosis\":\"healthy\",\"prescription\":\"rest\"}"))
				.andReturn().getResponse().getStatus();
	}
}
