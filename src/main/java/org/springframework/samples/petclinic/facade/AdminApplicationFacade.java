package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.samples.petclinic.security.FieldCrypto;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminApplicationFacade {
	private final ApplicationService applications;
	private final UserService users;
	private final HospitalService hospitals;
	private final PasswordEncoder passwords;
	private final FieldCrypto crypto;

	public List<ApplicationView> list(CurrentUser actor) {
		actor.require(UserRole.ADMIN);
		return applications.findAllByOrderByIdDesc().stream().map(a -> new ApplicationView(a.getId(),
				a.getHospitalName(), a.getAddress(), a.getPhone(),
				crypto.decrypt("applications.phone", a.getApplicantPhoneEncrypted()), a.getStatus())).toList();
	}

	@Transactional
	public Id approve(CurrentUser actor, Long id, Credentials manager) {
		actor.require(UserRole.ADMIN);
		HospitalApplication a = pending(id);
		a.decide(ApplicationStatus.APPROVED);
		Hospital hospital = hospitals.save(new Hospital(a, a.getHospitalName(), a.getAddress(), a.getPhone()));
		users.save(new User(manager.loginId(), passwords.encode(manager.password()), UserRole.HOSPITAL_MANAGER, hospital));
		return new Id(hospital.getId());
	}

	@Transactional
	public void reject(CurrentUser actor, Long id) {
		actor.require(UserRole.ADMIN);
		pending(id).decide(ApplicationStatus.REJECTED);
	}

	private HospitalApplication pending(Long id) {
		HospitalApplication a = applications.findLockedById(id);
		Rules.require(a.getStatus() == ApplicationStatus.PENDING);
		return a;
	}
}
