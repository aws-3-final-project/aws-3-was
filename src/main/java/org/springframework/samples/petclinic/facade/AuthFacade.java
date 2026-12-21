package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.samples.petclinic.security.CurrentUserProvider;
import org.springframework.samples.petclinic.security.SessionIdentity;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthFacade implements CurrentUserProvider {
	private final SessionIdentity session;
	private final UserService users;
	private final OwnerService owners;
	private final OwnerProfileCodec profiles;
	private final PasswordEncoder passwords;

	@Transactional
	public Id signup(Signup input) {
		Credentials c = input.credentials();
		User user = users.save(new User(c.loginId(), passwords.encode(c.password()), UserRole.CUSTOMER, null));
		owners.save(new Owner(user, profiles.encrypt(input.name(), input.phone())));
		return new Id(user.getId());
	}

	@Transactional
	public CurrentUser login(Credentials input) {
		User user = authenticate(input);
		if (!users.recordActiveLogin(user.getId(), user.getSessionVersion())) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}
		CurrentUser actor = identity(user);
		session.startAfterCommit(actor, user.getSessionVersion());
		return actor;
	}

	public void verify(Credentials input) {
		authenticate(input);
	}

	public void logout() {
		session.end();
	}

	public void logoutAll() {
		CurrentUser actor = getCurrentUser();
		if (actor == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}
		session.end();
		session.revokeAll(actor.userId());
	}

	@Override
	public @Nullable CurrentUser getCurrentUser() {
		CurrentUser actor = session.getCurrentUser();
		if (actor == null) {
			return null;
		}
		Long version = session.getVersion();
		if (version != null && users.findById(actor.userId())
				.filter(u -> u.getStatus() == UserStatus.ACTIVE && u.getSessionVersion() == version)
				.map(this::identity).filter(actor::equals).isPresent()) {
			return actor;
		}
		session.end();
		if (version != null) {
			session.revokeStale(actor, version);
		}
		return null;
	}

	private User authenticate(Credentials input) {
		return users.findByLoginId(input.loginId())
				.filter(u -> passwords.matches(input.password(), u.getPasswordHash()))
				.filter(u -> u.getStatus() == UserStatus.ACTIVE)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
	}

	private CurrentUser identity(User user) {
		return new CurrentUser(user.getId(), user.getRole(),
				user.getHospital() == null ? null : user.getHospital().getId());
	}
}
