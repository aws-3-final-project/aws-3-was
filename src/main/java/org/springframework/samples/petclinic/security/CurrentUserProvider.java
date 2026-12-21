package org.springframework.samples.petclinic.security;

public interface CurrentUserProvider {
	@org.jspecify.annotations.Nullable CurrentUser getCurrentUser();
}
