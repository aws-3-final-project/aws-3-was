package org.springframework.samples.petclinic.security;

import org.springframework.samples.petclinic.entity.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public record CurrentUser(Long userId, UserRole role, Long hospitalId) implements java.io.Serializable {
	public void require(UserRole expected) {
		boolean staff = expected == UserRole.HOSPITAL_MANAGER || expected == UserRole.VET;
		if (userId == null || role != expected || staff != (hospitalId != null)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
	}
}
