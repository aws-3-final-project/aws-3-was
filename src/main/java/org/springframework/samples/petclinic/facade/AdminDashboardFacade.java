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
public class AdminDashboardFacade {
	private final HospitalService hospitals;
	private final AppointmentService appointments;
	private final UserService users;

	public Dashboard summary(CurrentUser actor) {
		actor.require(UserRole.ADMIN);
		return new Dashboard(hospitals.count(), appointments.count(), users.count());
	}
}
