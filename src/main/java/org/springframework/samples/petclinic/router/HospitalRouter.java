package org.springframework.samples.petclinic.router;

import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.facade.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.samples.petclinic.security.RequiresRole;
import org.springframework.samples.petclinic.entity.UserRole;

@RestController
@RequestMapping("/api/hospital")
@RequiredArgsConstructor
@RequiresRole(UserRole.HOSPITAL_MANAGER)
public class HospitalRouter {
	private final HospitalProfileFacade hospitalProfile;
	private final HospitalStaffFacade hospitalStaff;
	private final HospitalAppointmentFacade hospitalAppointment;

	@PutMapping("/profile")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateHospitalProfile(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody Profile input) {
		hospitalProfile.update(actor, input);
	}

	@GetMapping("/vets")
	public List<VetView> listHospitalStaff(@RequestAttribute("actor") CurrentUser actor) {
		return hospitalStaff.list(actor);
	}

	@PostMapping("/vets")
	@ResponseStatus(HttpStatus.CREATED)
	public Id createHospitalStaff(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody NewVet input) {
		return hospitalStaff.create(actor, input);
	}

	@PutMapping("/vets/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateHospitalStaff(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Staff input) {
		hospitalStaff.update(actor, id, input);
	}

	@GetMapping("/appointments")
	public List<AppointmentView> listHospitalAppointment(@RequestAttribute("actor") CurrentUser actor) {
		return hospitalAppointment.list(actor);
	}

	@PostMapping("/appointments/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void approveHospitalAppointment(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id) {
		hospitalAppointment.approve(actor, id);
	}

	@PatchMapping("/appointments/{id}/schedule")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void rescheduleHospitalAppointment(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Schedule input) {
		hospitalAppointment.reschedule(actor, id, input);
	}

	@PatchMapping("/vets/{id}/status")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void changeVetStatus(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id,
			@Valid @RequestBody Status input) {
		hospitalStaff.changeStatus(actor, id, input);
	}

	@GetMapping("/profile")
	public HospitalView getProfile(@RequestAttribute("actor") CurrentUser actor) {
		return hospitalProfile.get(actor);
	}
}
