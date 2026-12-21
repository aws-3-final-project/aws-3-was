package org.springframework.samples.petclinic.router;

import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.facade.AuthFacade;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthRouter {
	private final AuthFacade auth;

	public record CsrfView(String headerName, String token) {}

	@GetMapping("/csrf")
	public CsrfView csrf(@RequestAttribute("_csrf") CsrfToken token) {
		return new CsrfView(token.getHeaderName(), token.getToken());
	}

	@PostMapping("/login")
	public CurrentUser login(@Valid @RequestBody Credentials input) {
		return auth.login(input);
	}

	@GetMapping("/me")
	public CurrentUser me() {
		CurrentUser actor = auth.getCurrentUser();
		if (actor == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
		}
		return actor;
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout() {
		auth.logout();
	}

	@PostMapping("/logout-all")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logoutAll() {
		auth.logoutAll();
	}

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
