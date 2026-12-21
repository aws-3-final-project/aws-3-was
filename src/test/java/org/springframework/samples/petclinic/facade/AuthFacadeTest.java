package org.springframework.samples.petclinic.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.samples.petclinic.dto.Requests.Credentials;
import org.springframework.samples.petclinic.entity.User;
import org.springframework.samples.petclinic.entity.UserRole;
import org.springframework.samples.petclinic.security.SessionIdentity;
import org.springframework.samples.petclinic.service.OwnerService;
import org.springframework.samples.petclinic.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthFacadeTest {
	@Test
	void unknownAccountStillChecksPasswordAndCannotAuthenticateEvenIfDummyMatches() {
		var users = mock(UserService.class);
		var passwords = mock(PasswordEncoder.class);
		var session = mock(SessionIdentity.class);
		when(passwords.encode(anyString())).thenReturn("dummy-hash");
		when(passwords.matches("test-password", "dummy-hash")).thenReturn(true);
		when(users.findByLoginId("missing")).thenReturn(Optional.empty());
		when(users.findByLoginId("known")).thenReturn(Optional.of(
				new User("known", "real-hash", UserRole.CUSTOMER, null)));
		var auth = new AuthFacade(session, users, mock(OwnerService.class), mock(OwnerProfileCodec.class), passwords);

		for (String id : new String[]{"missing", "known"}) {
			var credentials = new Credentials(id, "test-password");
			assertThatThrownBy(() -> auth.login(credentials)).isInstanceOfSatisfying(ResponseStatusException.class,
					ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
			assertThatThrownBy(() -> auth.verify(credentials)).isInstanceOfSatisfying(ResponseStatusException.class,
					ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
		}
		verify(passwords).encode(anyString());
		verify(passwords, times(2)).matches("test-password", "dummy-hash");
		verify(passwords, times(2)).matches("test-password", "real-hash");
		verifyNoInteractions(session);
	}
}
