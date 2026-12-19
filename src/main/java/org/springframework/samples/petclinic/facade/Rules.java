package org.springframework.samples.petclinic.facade;

import org.springframework.http.HttpStatus;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.service.AppointmentService;
import org.springframework.samples.petclinic.service.PetService;
import java.time.LocalDateTime;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

final class Rules {
	private Rules() {}

	static void require(boolean allowed) {
		if (!allowed) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid state transition");
		}
	}

	static void scope(Long actual, Long expected) {
		if (!expected.equals(actual)) {
			throw new ResourceNotFoundException("Resource not found");
		}
	}

	static void assignedTo(Appointment appointment, CurrentUser actor) {
		scope(appointment.getHospital().getId(), actor.hospitalId());
		scope(appointment.getVet().getHospital().getId(), actor.hospitalId());
		scope(appointment.getVet().getUser().getId(), actor.userId());
	}

	static void bookable(Vet vet, Long hospitalId) {
		scope(vet.getHospital().getId(), hospitalId);
		User user = vet.getUser();
		require(user.getRole() == UserRole.VET && user.getStatus() == UserStatus.ACTIVE);
		scope(user.getHospital().getId(), hospitalId);
	}

	// Both booking queries lock the vet and account first. Always lock the pet second.
	static void reserveSlot(PetService pets, AppointmentService appointments, Pet pet, Vet vet,
			LocalDateTime time, Long excludeId) {
		pets.lockSchedule(pet.getId());
		appointments.checkSlot(pet.getId(), vet.getId(), time, excludeId);
	}
}
