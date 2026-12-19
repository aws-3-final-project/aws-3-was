package org.springframework.samples.petclinic.router;

import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.facade.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthRouter {
	private final AuthFacade auth;

	@PostMapping("/signup")
	@ResponseStatus(HttpStatus.CREATED)
	public Id signup(@Valid @RequestBody Signup input) {
		return auth.signup(input);
	}

	@PostMapping("/verify-credentials")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void verifyCredentials(@Valid @RequestBody Credentials input) {
		auth.verify(input);
	}
}
