package org.springframework.samples.petclinic.facade;

import java.util.List;
import org.springframework.samples.petclinic.security.SessionIdentity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminAccountFacade {
	private final UserService users;
	private final SessionIdentity session;

	@Transactional
	public void change(CurrentUser actor, Long id, Status input) {
		actor.require(UserRole.ADMIN);
		User user = users.findLockedById(id);
		Rules.require(!id.equals(actor.userId()) && user.getStatus() != UserStatus.WITHDRAWN);
		long previousVersion = user.getSessionVersion();
		if (user.changeStatus(input.status())) {
			session.revokeAfterCommit(user.getId(), previousVersion);
		}
	}

	public List<AccountView> list(CurrentUser actor, Long after) {
		actor.require(UserRole.ADMIN);
		return users.list(after).stream().map(u -> new AccountView(u.getId(), u.getLoginId(), u.getRole(),
				u.getStatus(), u.getHospital() == null ? null : u.getHospital().getId())).toList();
	}
}
