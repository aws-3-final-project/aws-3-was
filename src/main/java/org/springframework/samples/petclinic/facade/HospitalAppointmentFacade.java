package org.springframework.samples.petclinic.facade;

import org.springframework.transaction.annotation.Isolation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import java.util.List;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HospitalAppointmentFacade {
	private final AppointmentService appointments;
	private final PetService pets;

	public List<AppointmentView> list(CurrentUser actor) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		var results = appointments.findByHospitalIdOrderByScheduledAt(actor.hospitalId());
		for (var a : results) {
			Rules.scope(a.getHospital().getId(), actor.hospitalId());
		}
		return results.stream().map(AppointmentView::of).toList();
	}

	@Transactional
	public void approve(CurrentUser actor, Long id) {
		Appointment a = locked(actor, id);
		Rules.require(a.getStatus() == AppointmentStatus.REQUESTED);
		a.changeStatus(AppointmentStatus.APPROVED);
	}

	@Transactional(isolation = Isolation.READ_COMMITTED)
	public void reschedule(CurrentUser actor, Long id, Schedule input) {
		Appointment a = locked(actor, id);
		Rules.require(a.isOpen());
		Rules.reserveSlot(pets, appointments, a.getPet(), a.getVet(), input.scheduledAt(), id);
		a.reschedule(input.scheduledAt());
	}

	private Appointment locked(CurrentUser actor, Long id) {
		actor.require(UserRole.HOSPITAL_MANAGER);
		Appointment a = appointments.lockByIdAndHospitalId(id, actor.hospitalId());
		Rules.scope(a.getHospital().getId(), actor.hospitalId());
		Rules.bookable(a.getVet(), actor.hospitalId());
		return a;
	}
}
