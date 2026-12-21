package org.springframework.samples.petclinic.facade;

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
public class HospitalProfileFacade {
	private final HospitalService hospitals;

	@Transactional
	public void update(CurrentUser actor, Profile input) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		hospitals.findById(actor.hospitalId()).update(input.name(), input.address(), input.phone());
	}

	public HospitalView get(CurrentUser actor) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		return HospitalView.of(hospitals.findById(actor.hospitalId()));
	}
}
