package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.samples.petclinic.security.FieldCrypto;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthFacade {
	private final UserService users;
	private final OwnerService owners;
	private final FieldCrypto crypto;
	private final PasswordEncoder passwords;

	@Transactional
	public Id signup(Signup input) {
		Credentials c = input.credentials();
		User user = users.save(new User(c.loginId(), passwords.encode(c.password()), UserRole.CUSTOMER, null));
		owners.save(new Owner(user, crypto.encrypt("owners.name", input.name()),
				crypto.encrypt("owners.phone", input.phone()), crypto.phoneHash(input.phone())));
		return new Id(user.getId());
	}

	// Credential check only. The future session adapter will consume this identity.
	public CurrentUser verify(Credentials input) {
		User user = users.findByLoginId(input.loginId())
				.filter(u -> passwords.matches(input.password(), u.getPasswordHash()))
				.filter(u -> u.getStatus() == UserStatus.ACTIVE)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		return new CurrentUser(user.getId(), user.getRole(),
				user.getHospital() == null ? null : user.getHospital().getId());
	}
}
