package org.springframework.samples.petclinic;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;
import org.springframework.samples.petclinic.facade.*;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.samples.petclinic.service.*;

// Deliberately return out-of-scope rows to test the second check independently of SQL.
class ScopeTest {
	private final AppointmentService appointments = mock(AppointmentService.class);
	private final PetService pets = mock(PetService.class);
	private final VetService vets = mock(VetService.class);

	@Test
	void customerRejectsAnotherOwnersPetAndBooking() {
		var actor = new CurrentUser(1L, UserRole.CUSTOMER, null);
		Pet pet = mock(Pet.class);
		when(pet.ownerUserId()).thenReturn(2L);
		var booking = new Appointment(null, null, pet, null);
		when(pets.findByOwnerUserId(1L)).thenReturn(List.of(pet));
		when(appointments.findByPetOwnerUserIdOrderByScheduledAt(1L)).thenReturn(List.of(booking));

		var animals = new CustomerPetFacade(mock(OwnerService.class), pets, mock(PetTypeService.class));
		var bookings = new CustomerAppointmentFacade(appointments, mock(HospitalService.class), vets, pets);
		assertThatThrownBy(() -> animals.list(actor)).isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> bookings.list(actor)).isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void hospitalRejectsForeignBookingsAndStaff() {
		var actor = new CurrentUser(1L, UserRole.HOSPITAL_MANAGER, 10L);
		Hospital other = mock(Hospital.class);
		when(other.getId()).thenReturn(20L);
		var vet = new Vet(other, null, "Kim", null);
		var booking = new Appointment(other, vet, null, null);
		when(vets.findByHospitalId(10L)).thenReturn(List.of(vet));
		when(appointments.findByHospitalIdOrderByScheduledAt(10L)).thenReturn(List.of(booking));

		var staff = new HospitalStaffFacade(mock(UserService.class), vets, mock(SpecialtyService.class),
				mock(org.springframework.security.crypto.password.PasswordEncoder.class),
				mock(org.springframework.samples.petclinic.security.SessionIdentity.class));
		var bookings = new HospitalAppointmentFacade(appointments, pets);
		assertThatThrownBy(() -> staff.list(actor)).isInstanceOf(ResourceNotFoundException.class);
		assertThatThrownBy(() -> bookings.list(actor)).isInstanceOf(ResourceNotFoundException.class);
	}

	@Test
	void vetRejectsColleaguesBookingAtSameHospital() {
		var actor = new CurrentUser(1L, UserRole.VET, 10L);
		Hospital hospital = mock(Hospital.class);
		when(hospital.getId()).thenReturn(10L);
		User colleague = mock(User.class);
		when(colleague.getId()).thenReturn(2L);
		var booking = new Appointment(hospital, new Vet(hospital, colleague, "Kim", null), null, null);
		when(appointments.findByHospitalIdAndVetUserIdOrderByScheduledAt(10L, 1L)).thenReturn(List.of(booking));

		var schedule = new VetScheduleFacade(appointments, pets);
		assertThatThrownBy(() -> schedule.list(actor)).isInstanceOf(ResourceNotFoundException.class);
	}
}
