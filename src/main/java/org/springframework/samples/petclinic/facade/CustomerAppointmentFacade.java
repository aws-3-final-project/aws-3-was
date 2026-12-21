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
import java.time.LocalDateTime;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerAppointmentFacade {
	private final AppointmentService appointments;
	private final HospitalService hospitals;
	private final VetService vets;
	private final PetService pets;

	public List<AppointmentView> list(CurrentUser actor) {
		actor.require(UserRole.CUSTOMER);
		var results = appointments.findByPetOwnerUserIdOrderByScheduledAt(actor.userId());
		for (var a : results) {
			Rules.scope(a.getPet().ownerUserId(), actor.userId());
		}
		return results.stream().map(AppointmentView::of).toList();
	}

	@Transactional(isolation = Isolation.READ_COMMITTED)
	public Id book(CurrentUser actor, Booking input) {
		Pet pet = Rules.ownedPet(pets, actor, input.petId());
		Vet vet = vets.lockForBooking(input.vetId(), input.hospitalId());
		Rules.bookable(vet, input.hospitalId());
		Hospital hospital = hospitals.findById(input.hospitalId());
		Rules.reserveSlot(pets, appointments, pet, vet, input.scheduledAt(), null);
		return new Id(appointments.save(new Appointment(hospital, vet, pet, input.scheduledAt())).getId());
	}

	@Transactional
	public void cancel(CurrentUser actor, Long id) {
		actor.require(UserRole.CUSTOMER);
		Appointment a = appointments.lockByIdAndPetOwnerUserId(id, actor.userId());
		Rules.scope(a.getPet().ownerUserId(), actor.userId());
		Rules.require(a.isOpen());
		a.changeStatus(AppointmentStatus.CANCELLED);
	}

	public List<LocalDateTime> availableSlots(CurrentUser actor, Availability input) {
		Pet pet = Rules.ownedPet(pets, actor, input.petId());
		Vet vet = vets.findByIdAndHospitalId(input.vetId(), input.hospitalId());
		Rules.bookable(vet, input.hospitalId());
		return appointments.availableSlots(pet.getId(), vet.getId(), input.date());
	}
}
