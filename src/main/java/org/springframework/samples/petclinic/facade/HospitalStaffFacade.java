package org.springframework.samples.petclinic.facade;

import org.springframework.samples.petclinic.security.SessionIdentity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HospitalStaffFacade {
	private final UserService users;
	private final VetService vets;
	private final SpecialtyService specialties;
	private final PasswordEncoder passwords;
	private final SessionIdentity session;

	public List<VetView> list(CurrentUser actor) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		var results = vets.findByHospitalId(actor.hospitalId());
		for (var vet : results) {
			Rules.scope(vet.getHospital().getId(), actor.hospitalId());
		}
		return results.stream().map(VetView::of).toList();
	}

	@Transactional
	public Id create(CurrentUser actor, NewVet input) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		User manager = users.findByIdAndHospitalId(actor.userId(), actor.hospitalId());
		Rules.require(manager.getRole() == UserRole.HOSPITAL_MANAGER && manager.getStatus() == UserStatus.ACTIVE);
		Hospital hospital = manager.getHospital();
		Rules.scope(hospital.getId(), actor.hospitalId());
		Credentials c = input.credentials();
		User user = users.save(new User(c.loginId(), passwords.encode(c.password()), UserRole.VET, hospital));
		return new Id(vets.save(new Vet(hospital, user, input.staff().name(), resolve(input.staff()))).getId());
	}

	@Transactional
	public void update(CurrentUser actor, Long id, Staff input) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		Vet vet = vets.findByIdAndHospitalId(id, actor.hospitalId());
		Rules.scope(vet.getHospital().getId(), actor.hospitalId());
		vet.update(input.name(), resolve(input));
	}

	private Set<Specialty> resolve(Staff input) {
		Set<Specialty> result = new HashSet<>(specialties.findByIdIn(input.specialtyIds()));
		if (result.size() != input.specialtyIds().size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown specialty");
		}
		return result;
	}

	@Transactional
	public void changeStatus(CurrentUser actor, Long id, Status input) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		Vet vet = vets.findByIdAndHospitalId(id, actor.hospitalId());
		User user = users.findLockedById(vet.getUser().getId());
		Rules.require(user.getRole() == UserRole.VET && user.getStatus() != UserStatus.WITHDRAWN);
		Rules.scope(user.getHospital().getId(), actor.hospitalId());
		Rules.require(input.status() != UserStatus.WITHDRAWN);
		long previousVersion = user.getSessionVersion();
		if (user.changeStatus(input.status())) {
			session.revokeAfterCommit(user.getId(), previousVersion);
		}
	}
}
