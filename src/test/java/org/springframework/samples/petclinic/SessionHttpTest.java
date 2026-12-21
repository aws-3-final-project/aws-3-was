package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.HttpCookie;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.facade.AdminApplicationFacade;
import org.springframework.samples.petclinic.facade.HospitalApplicationFacade;
import org.springframework.samples.petclinic.facade.HospitalStaffFacade;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.samples.petclinic.entity.UserRole;
import org.springframework.samples.petclinic.entity.UserStatus;
import org.springframework.samples.petclinic.facade.AdminAccountFacade;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.samples.petclinic.security.FieldCrypto;
import tools.jackson.databind.ObjectMapper;

class SessionHttpTest extends MySqlTest {
	@Value("${local.server.port}") int port;
	@Autowired JdbcTemplate jdbc;
	@Autowired FieldCrypto crypto;
	@Autowired Environment env;
	@MockitoSpyBean FindByIndexNameSessionRepository<? extends Session> sessions;
	@Autowired StringRedisTemplate redisKeys;
	@Autowired AdminAccountFacade admin;

	private final HttpClient client = HttpClient.newHttpClient();
	private final ObjectMapper mapper = new ObjectMapper();
	private String cookie;
	private String token;

	private HttpResponse<String> request(String method, String path, String body, int status) throws Exception {
		var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/" + path))
				.header("Content-Type", "application/json")
				.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
		if (cookie != null) builder.header("Cookie", cookie);
		if (token != null) builder.header("X-CSRF-TOKEN", token);
		var result = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(result.statusCode()).as(method + " " + path.split("[?]", 2)[0]).isEqualTo(status);
		return result;
	}

	private void csrf() throws Exception {
		var response = request("GET", "auth/csrf", null, 200);
		response.headers().firstValue("Set-Cookie").ifPresent(c -> cookie = c.split(";")[0]);
		var data = mapper.readTree(response.body());
		assertThat(data.get("headerName").asString()).isEqualTo("X-CSRF-TOKEN");
		token = data.get("token").asString();
	}

	@Test
	void clientErrorsRequireLoginAndCsrfWithoutCreatingAnonymousSessions() throws Exception {
		String report = """
				{"level":"error","message":"test browser error"}
				""";
		var anonymous = request("POST", "client-errors", report, 401);
		assertThat(anonymous.headers().allValues("Set-Cookie")).isEmpty();
		csrf();
		request("POST", "client-errors", report, 401);

		login("error-reporter", true);
		String validToken = token;
		token = null;
		request("POST", "client-errors", report, 403);
		token = validToken;
		request("POST", "client-errors", report, 204);
		request("POST", "auth/logout", null, 204);
		var expired = request("POST", "client-errors", report, 401);
		assertThat(expired.headers().allValues("Set-Cookie")).allMatch(value -> value.contains("Max-Age=0"));
	}

	@Test
	void csrfParameterCannotReplaceHeader() throws Exception {
		csrf();
		String parameter = java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
		token = null;
		request("POST", "auth/logout?_csrf=" + parameter, null, 403);
	}

	@Test
	void browserFlow() throws Exception {
		String credentials = """
				{"loginId":"web-user","password":"client-test-123"}
				""";
		request("GET", "auth/me", null, 401);
		request("POST", "auth/login", credentials, 403);
		csrf();
		request("POST", "auth/signup", """
				{"credentials":%s,"name":"Kim","phone":"010-1111"}
				""".formatted(credentials), 201);
		request("POST", "auth/login", credentials.replace("123","456"), 401);
		var login = request("POST", "auth/login", credentials, 200);
		String setCookie = login.headers().firstValue("Set-Cookie").orElseThrow();
		assertThat(setCookie).contains("VITAPET_SESSION=", "Path=/api", "HttpOnly", "Secure", "SameSite=Lax");
		assertThat(setCookie.split(";")[0]).isNotEqualTo(cookie);
		cookie = setCookie.split(";")[0];
		var me = mapper.readTree(request("GET", "auth/me", null, 200).body());
		assertThat(me.get("role").asString()).isEqualTo("CUSTOMER");
		assertThat(me.get("hospitalId").isNull()).isTrue();
		assertThat(me.get("userId").asLong()).isPositive();
		request("GET", "hospital/profile", null, 403);
		long userId = me.get("userId").asLong();
		String phoneHash = "select phone_hash from owners where user_id = ?";
		assertThat(request("GET", "customer/profile", null, 200).body()).contains("Kim", "010-1111");
		assertThat(jdbc.queryForObject(phoneHash, byte[].class, userId)).isEqualTo(crypto.phoneHash("0101111"));
		request("POST", "auth/logout", null, 403);
		csrf();
		request("PUT", "customer/profile", """
				{"name":"Lee","phone":"010-2222"}
				""", 204);
		assertThat(request("GET", "customer/profile", null, 200).body()).contains("Lee", "010-2222");
		assertThat(jdbc.queryForObject(phoneHash, byte[].class, userId)).isEqualTo(crypto.phoneHash("0102222"));
		assertThat(request("POST", "auth/logout", null, 204).headers().firstValue("Set-Cookie").orElseThrow())
				.contains("Max-Age=0");
		request("GET", "auth/me", null, 401);
		csrf();
		cookie = request("POST", "auth/login", credentials, 200).headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
		jdbc.update("update users set status='SUSPENDED' where login_id='web-user'");
		request("GET", "customer/profile", null, 401);
		request("GET", "auth/me", null, 401);
	}

	private ConfigurableApplicationContext replica() {
		String[] args = Stream.of("spring.datasource.url", "spring.datasource.driver-class-name",
				"vitapet.encryption-key", "vitapet.phone-key", "spring.data.redis.host", "spring.data.redis.port",
				"spring.session.data.redis.namespace").map(key -> "--" + key + "=" + env.getRequiredProperty(key))
				.toArray(String[]::new);
		return new SpringApplicationBuilder(PetClinicApplication.class).profiles("test")
				.properties("server.port=0").registerShutdownHook(false).run(args);
	}

	private long login(String name, boolean signup) throws Exception {
		cookie = null;
		token = null;
		csrf();
		String credentials = """
				{"loginId":"%s","password":"client-test-123"}
				""".formatted(name);
		if (signup) {
			request("POST", "auth/signup", """
					{"credentials":%s,"name":"SessionTest","phone":"010-5555"}
					""".formatted(credentials), 201);
		}
		var response = request("POST", "auth/login", credentials, 200);
		cookie = response.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
		csrf();
		return mapper.readTree(response.body()).get("userId").asLong();
	}

	@Test
	void sessionsSurviveReplicaReplacementAndLogoutIsScoped() throws Exception {
		int originalPort = port;
		long id;
		try (var a = replica()) {
			port = a.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
			id = login("replica-user", true);
			port = originalPort;
			request("GET", "auth/me", null, 200);
		}
		String chrome = cookie;
		String chromeToken = token;
		try (var c = replica()) {
			port = c.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
			request("GET", "auth/me", null, 200);
			login("replica-user", false);
			String edge = cookie;
			assertThat(edge).isNotEqualTo(chrome);
			assertThat(sessions.findByPrincipalName(Long.toString(id))).hasSize(2);
			cookie = chrome;
			token = chromeToken;
			request("POST", "auth/logout", null, 204);
			port = originalPort;
			request("GET", "auth/me", null, 401);
			cookie = edge;
			request("GET", "auth/me", null, 200);
			assertThat(sessions.findByPrincipalName(Long.toString(id))).hasSize(1);
			login("replica-user", false);
			request("POST", "auth/logout-all", null, 204);
			request("GET", "auth/me", null, 401);
			cookie = edge;
			port = c.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
			request("GET", "auth/me", null, 401);
			assertThat(sessions.findByPrincipalName(Long.toString(id))).isEmpty();
		}
	}

	@ParameterizedTest
	@EnumSource(value = UserStatus.class, names = {"SUSPENDED", "WITHDRAWN"})
	void inactiveAccountRevokesBothBrowsersAfterCommit(UserStatus status) throws Exception {
		String name = "indexed-" + status.name().toLowerCase(java.util.Locale.ROOT);
		long id = login(name, true);
		login(name, false);
		assertThat(sessions.findByPrincipalName(Long.toString(id))).hasSize(2);
		admin.change(new CurrentUser(901L, UserRole.ADMIN, null), id, new Status(status));
		assertThat(sessions.findByPrincipalName(Long.toString(id))).isEmpty();
		request("GET", "auth/me", null, 401);
	}

	@Test
	void rolledBackSuspensionKeepsSession(@Autowired PlatformTransactionManager transactions) throws Exception {
		long id = login("rollback-status", true);
		new TransactionTemplate(transactions).executeWithoutResult(tx -> {
			admin.change(new CurrentUser(901L, UserRole.ADMIN, null), id, new Status(UserStatus.SUSPENDED));
			tx.setRollbackOnly();
		});
		request("GET", "auth/me", null, 200);
	}

	@Test
	void expirationIsIndependentOfHashRetention() throws Exception {
		String principal = Long.toString(login("expire-user", true));
		String first = cookie;
		var session = sessions.findByPrincipalName(principal).values().iterator().next();
		String namespace = env.getRequiredProperty("spring.session.data.redis.namespace");
		String prefix = namespace + ":sessions:";
		String index = namespace + ":index:" + FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME + ":" + principal;
		assertThat(redisKeys.opsForSet().size(index)).isEqualTo(1L);
		assertThat(redisKeys.keys(namespace + ":expirations:*")).isNotEmpty();
		assertThat(session.getAttributeNames()).containsExactlyInAnyOrder(
				FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME,
				"org.springframework.samples.petclinic.security.SessionIdentity",
				"org.springframework.samples.petclinic.security.SessionIdentity.version",
				"org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository.CSRF_TOKEN");
		assertThat(session.getMaxInactiveInterval()).isEqualTo(Duration.ofMinutes(30));
		assertThat(redisKeys.getExpire(prefix + session.getId())).isBetween(2090L, 2100L);
		assertThat(redisKeys.getExpire(prefix + "expires:" + session.getId())).isBetween(1790L, 1800L);
		login("expire-user", false);
		String second = cookie;
		shorten(sessions, session.getId());
		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5))
				.until(() -> !redisKeys.hasKey(prefix + "expires:" + session.getId()));
		cookie = first;
		request("GET", "auth/me", null, 401);
		assertThat(redisKeys.hasKey(prefix + session.getId())).isTrue();
		cookie = second;
		request("GET", "auth/me", null, 200);
		assertThat(sessions.findByPrincipalName(principal)).hasSize(1);
		org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(4))
				.untilAsserted(() -> assertThat(redisKeys.opsForSet().size(index)).isEqualTo(1L));
	}

	private static <S extends Session> void shorten(FindByIndexNameSessionRepository<S> repository, String id) {
		S session = repository.findById(id);
		session.setMaxInactiveInterval(Duration.ofSeconds(1));
		repository.save(session);
	}

	@Test
	void invalidRoleRevokesAllSessions() throws Exception {
		long id = login("role-user", true);
		login("role-user", false);
		jdbc.update("update users set role='ADMIN' where id=?", id);
		request("GET", "customer/profile", null, 401);
		assertThat(sessions.findByPrincipalName(Long.toString(id))).isEmpty();
	}

	private static AutoCloseable pauseRedis(Duration duration) throws Exception {
		var pause = redis.execInContainer("redis-cli", "CLIENT", "PAUSE", Long.toString(duration.toMillis()), "ALL");
		assertThat(pause.getExitCode()).isZero();
		assertThat(pause.getStdout().trim()).isEqualTo("OK");
		return () -> {
			var resume = redis.execInContainer("redis-cli", "CLIENT", "UNPAUSE");
			assertThat(resume.getExitCode()).isZero();
			assertThat(resume.getStdout().trim()).isEqualTo("OK");
		};
	}

	@Test
	void redisTimeoutFailsClosedAndRecovers() throws Exception {
		login("outage-user", true);
		try (var pause = pauseRedis(Duration.ofSeconds(3))) {
			request("GET", "customer/profile", null, 503);
		}
		request("GET", "auth/me", null, 200);
	}

	@Test
	void freshLoginSurvivesStaleCookie() throws Exception {
		long id = login("fresh-user", true);
		String old = cookie;
		jdbc.update("update users set role='ADMIN' where id=?", id);
		login("fresh-user", false);
		String fresh = cookie;
		request("GET", "auth/me", null, 200);
		cookie = old;
		request("GET", "auth/me", null, 401);
		cookie = fresh;
		request("GET", "auth/me", null, 200);
	}

	@Test
	void unchangedStatusKeepsSession() throws Exception {
		long id = login("active-user", true);
		admin.change(new CurrentUser(901L, UserRole.ADMIN, null), id, new Status(UserStatus.ACTIVE));
		request("GET", "auth/me", null, 200);
	}

	@Test
	void failedRedisCleanupCannotReviveSessionAfterReactivation() throws Exception {
		long id = login("reactivation", true);
		String stale = cookie;
		var operator = new CurrentUser(901L, UserRole.ADMIN, null);
		// Block Redis longer than both after-commit cleanup attempts for both changes.
		try (var pause = pauseRedis(Duration.ofSeconds(12))) {
			for (var status : new UserStatus[]{UserStatus.SUSPENDED, UserStatus.ACTIVE}) {
				assertThatThrownBy(() -> admin.change(operator, id, new Status(status)))
						.isInstanceOf(QueryTimeoutException.class);
				assertThat(jdbc.queryForObject("select status from users where id=?", String.class, id))
						.isEqualTo(status.name());
			}
		}
		assertThat(sessions.findByPrincipalName(Long.toString(id))).hasSize(1);
		login("reactivation", false);
		String fresh = cookie;
		cookie = stale;
		request("GET", "auth/me", null, 401);
		cookie = fresh;
		request("GET", "auth/me", null, 200);
	}

	@Test
	void unchangedVetStatusKeepsSessionAndTransferInvalidatesOldCookie(
			@Autowired HospitalApplicationFacade applications, @Autowired AdminApplicationFacade approvals,
			@Autowired HospitalStaffFacade staff) throws Exception {
		var operator = new CurrentUser(901L, UserRole.ADMIN, null);
		var input = new Application(new Profile("Clinic", "Seoul", "02-123"), "010-123");
		long first = approvals.approve(operator, applications.submit(input).id(),
				new Credentials("transfer-manager", "client-test-123")).id();
		long second = approvals.approve(operator, applications.submit(input).id(),
				new Credentials("other-manager", "client-test-123")).id();
		long managerId = login("transfer-manager", false);
		var manager = new CurrentUser(managerId, UserRole.HOSPITAL_MANAGER, first);
		long vet = staff.create(manager, new NewVet(new Credentials("transfer-vet", "client-test-123"),
				new Staff("Vet", java.util.Set.of()))).id();
		long id = login("transfer-vet", false);
		staff.changeStatus(manager, vet, new Status(UserStatus.ACTIVE));
		request("GET", "auth/me", null, 200);
		String old = cookie;
		jdbc.update("update users set hospital_id=? where id=?", second, id);
		jdbc.update("update vets set hospital_id=? where id=?", second, vet);
		login("transfer-vet", false);
		String fresh = cookie;
		cookie = old;
		request("GET", "auth/me", null, 401);
		cookie = fresh;
		assertThat(mapper.readTree(request("GET", "auth/me", null, 200).body()).get("hospitalId").asLong())
				.isEqualTo(second);
	}

	@Test
	void loginSessionSaveFailureReturnsUnavailable() throws Exception {
		var credentials = """
				{"loginId":"save-failure","password":"client-test-123"}
				""";
		csrf();
		request("POST", "auth/signup", """
				{"credentials":%s,"name":"SessionTest","phone":"010-5555"}
				""".formatted(credentials), 201);
		var attempted = new AtomicBoolean();
		doAnswer(invocation -> {
			Session session = invocation.getArgument(0);
			if (session.getAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME) != null) {
				attempted.set(true);
				throw new RedisConnectionFailureException("Simulated login session save failure");
			}
			return invocation.callRealMethod();
		}).when(sessions).save(any());
		var failure = request("POST", "auth/login", credentials, 503);
		assertThat(attempted).isTrue();
		// The server may expire the old cookie, but must not issue a usable session cookie.
		String sessionName = env.getRequiredProperty("server.servlet.session.cookie.name");
		assertThat(failure.headers().allValues("Set-Cookie").stream()
				.flatMap(header -> HttpCookie.parse(header).stream())
				.filter(c -> sessionName.equals(c.getName())))
				.allMatch(HttpCookie::hasExpired);
		request("GET", "auth/me", null, 401);
	}

	@Test
	void redisTimeoutPreventsProfileChange() throws Exception {
		long id = login("write-failure", true);
		String sql = "select phone_hash from owners where user_id=?";
		byte[] previous = jdbc.queryForObject(sql, byte[].class, id);
		try (var pause = pauseRedis(Duration.ofSeconds(3))) {
			request("PUT", "customer/profile", """
					{"name":"Changed","phone":"010-8888"}
					""", 503);
		}
		assertThat(jdbc.queryForObject(sql, byte[].class, id)).isEqualTo(previous);
		assertThat(request("GET", "customer/profile", null, 200).body()).contains("SessionTest", "010-5555");
	}
}
