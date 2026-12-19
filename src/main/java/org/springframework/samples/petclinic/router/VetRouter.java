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
@RequestMapping("/api/vet")
@RequiredArgsConstructor
@RequiresRole(UserRole.VET)
public class VetRouter {
	private final VetScheduleFacade vetSchedule;
	private final MedicalRecordWriteFacade medicalRecordWrite;

	@GetMapping("/appointments")
	public List<AppointmentView> listVetSchedule(@RequestAttribute("actor") CurrentUser actor) {
		return vetSchedule.list(actor);
	}

	@PostMapping("/appointments/{id}/records")
	@ResponseStatus(HttpStatus.CREATED)
	public Id writeMedicalRecord(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Treatment input) {
		return medicalRecordWrite.write(actor, id, input);
	}
}
