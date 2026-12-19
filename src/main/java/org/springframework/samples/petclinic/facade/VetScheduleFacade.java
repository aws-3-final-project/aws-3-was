package org.springframework.samples.petclinic.facade;

import org.springframework.samples.petclinic.exception.ResourceNotFoundException;
import java.util.stream.Collectors;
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
public class VetScheduleFacade {
	private final AppointmentService appointments;
	private final PetService pets;

	public List<AppointmentView> list(CurrentUser actor) {
		actor.require(UserRole.VET);
		var results = appointments.findByHospitalIdAndVetUserIdOrderByScheduledAt(actor.hospitalId(), actor.userId());
		for (var a : results) {
			Rules.assignedTo(a, actor);
		}
		if (results.isEmpty()) {
			return List.of();
		}
		var patients = pets.findScheduledPets(actor.hospitalId(), actor.userId()).stream()
				.collect(Collectors.toMap(Pet::getId, PetView::of));
		return results.stream().map(a -> {
			PetView patient = patients.get(a.getPet().getId());
			if (patient == null) {
				throw new ResourceNotFoundException("Patient not found");
			}
			return AppointmentView.of(a, patient);
		}).toList();
	}
}
