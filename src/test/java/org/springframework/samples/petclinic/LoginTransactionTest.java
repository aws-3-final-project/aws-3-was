package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.springframework.dao.DataIntegrityViolationException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.samples.petclinic.dto.Requests.Credentials;
import org.springframework.samples.petclinic.dto.Requests.Signup;
import org.springframework.samples.petclinic.dto.Requests.Status;
import org.springframework.samples.petclinic.entity.UserRole;
import org.springframework.samples.petclinic.entity.UserStatus;
import org.springframework.samples.petclinic.facade.AdminAccountFacade;
import org.springframework.samples.petclinic.facade.AuthFacade;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.samples.petclinic.security.SessionIdentity;
import org.springframework.samples.petclinic.service.UserService;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

class LoginTransactionTest extends MySqlTest {
	@Autowired PlatformTransactionManager manager;
	@Autowired AuthFacade auth;
	@Autowired AdminAccountFacade admin;
	@Autowired UserService users;
	@Autowired SessionIdentity session;
	@Autowired JdbcTemplate jdbc;

	@BeforeEach
	void bindRequest() {
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
	}

	@AfterEach
	void releaseRequest() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	void concurrentSuspensionWinsOverStaleLogin() {
		var credentials = new Credentials("suspend-review", "sample-pass");
		Long id = auth.signup(new Signup(credentials, "Kim", "010123")).id();
		var login = new TransactionTemplate(manager);
		login.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
		var other = new TransactionTemplate(manager);
		other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

		Throwable error = catchThrowable(() -> login.executeWithoutResult(tx -> {
			// Hold an ACTIVE snapshot while the administrator commits a separate transaction.
			assertThat(users.findByLoginId(credentials.loginId()).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
			other.executeWithoutResult(ignored -> admin.change(new CurrentUser(901L, UserRole.ADMIN, null),
					id, new Status(UserStatus.SUSPENDED)));
			auth.login(credentials);
		}));

		assertThat(jdbc.queryForObject("select status from users where id=?", String.class, id)).isEqualTo("SUSPENDED");
		assertThat(error).isInstanceOfSatisfying(ResponseStatusException.class,
				ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
		assertThat(session.getCurrentUser()).isNull();
	}

	@Test
	void rollbackDoesNotCreateSession() {
		var credentials = new Credentials("rollback-review", "sample-pass");
		Long id = auth.signup(new Signup(credentials, "Kim", "010123")).id();
		new TransactionTemplate(manager).executeWithoutResult(tx -> {
			auth.login(credentials);
			tx.setRollbackOnly();
		});
		assertThat(session.getCurrentUser()).isNull();
		assertThat(jdbc.queryForObject("select last_login_at from users where id=?", String.class, id)).isNull();
	}

	@Test
	void sessionStartsOnlyAfterOutermostCommit() {
		var credentials = new Credentials("commit-review", "sample-pass");
		Long id = auth.signup(new Signup(credentials, "Kim", "010123")).id();
		new TransactionTemplate(manager).executeWithoutResult(tx -> {
			auth.login(credentials);
			assertThat(session.getCurrentUser()).isNull();
		});
		assertThat(session.getCurrentUser().userId()).isEqualTo(id);
		assertThat(jdbc.queryForObject("select last_login_at from users where id=?", String.class, id)).isNotNull();
	}

	@Test
	void failedOwnerInsertRollsBackSignup() {
		var credentials = new Credentials("signup-rollback", "client-test-123");
		// Bypass HTTP validation to force a database failure after users.save().
		var signup = new Signup(credentials, "K".repeat(1000), "010123");
		assertThatThrownBy(() -> auth.signup(signup)).isInstanceOf(DataIntegrityViolationException.class);
		assertThat(users.findByLoginId(credentials.loginId())).isEmpty();
	}
}
