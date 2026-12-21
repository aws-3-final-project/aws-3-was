package org.springframework.samples.petclinic.router;

import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.facade.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import jakarta.validation.Valid;
import java.util.List;
import java.time.LocalDateTime;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.samples.petclinic.security.RequiresRole;
import org.springframework.samples.petclinic.entity.UserRole;

@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
@RequiresRole(UserRole.CUSTOMER)
public class CustomerRouter {
	private final CustomerPetFacade customerPet;
	private final CustomerProfileFacade profile;
	private final CustomerAppointmentFacade customerAppointment;
	private final CustomerRecordFacade customerRecord;

	@GetMapping("/types")
	public List<Item> typesCustomerPet(@RequestAttribute("actor") CurrentUser actor) {
		return customerPet.types(actor);
	}

	@GetMapping("/pets")
	public List<PetView> listCustomerPet(@RequestAttribute("actor") CurrentUser actor) {
		return customerPet.list(actor);
	}

	@PostMapping("/pets")
	@ResponseStatus(HttpStatus.CREATED)
	public Id createCustomerPet(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody PetInput input) {
		return customerPet.create(actor, input);
	}

	@PutMapping("/pets/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateCustomerPet(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody PetInput input) {
		customerPet.update(actor, id, input);
	}

	@GetMapping("/appointments")
	public List<AppointmentView> listCustomerAppointment(@RequestAttribute("actor") CurrentUser actor) {
		return customerAppointment.list(actor);
	}

	@PostMapping("/appointments")
	@ResponseStatus(HttpStatus.CREATED)
	public Id bookCustomerAppointment(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody Booking input) {
		return customerAppointment.book(actor, input);
	}

	@PostMapping("/appointments/{id}/cancel")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void cancelCustomerAppointment(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id) {
		customerAppointment.cancel(actor, id);
	}

	@GetMapping("/pets/{petId}/records")
	public List<RecordView> listCustomerRecord(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long petId) {
		return customerRecord.list(actor, petId);
	}

	@GetMapping("/profile")
	public CustomerProfile getProfile(@RequestAttribute("actor") CurrentUser actor) {
		return profile.get(actor);
	}

	@PutMapping("/profile")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateProfile(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody CustomerProfile input) {
		profile.update(actor, input);
	}

	@GetMapping("/appointments/available-slots")
	public List<LocalDateTime> slots(@RequestAttribute("actor") CurrentUser actor,
			@Valid @ModelAttribute Availability input) {
		return customerAppointment.availableSlots(actor, input);
	}
}
