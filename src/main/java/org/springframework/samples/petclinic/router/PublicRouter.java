package org.springframework.samples.petclinic.router;

import org.springframework.web.bind.annotation.*;
import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.facade.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicRouter {
	private final HospitalSearchFacade hospitalSearch;
	private final HospitalApplicationFacade hospitalApplication;

	@GetMapping("/hospitals")
	public List<HospitalView> searchHospitals(@RequestParam(defaultValue = "") String name,
			@RequestParam(required = false) Long specialtyId) {
		return hospitalSearch.search(name, specialtyId);
	}

	@GetMapping("/hospitals/{hospitalId}/vets")
	public List<VetView> searchVets(@PathVariable Long hospitalId, @RequestParam(defaultValue = "") String name) {
		return hospitalSearch.staff(hospitalId, name);
	}

	@GetMapping("/specialties")
	public List<Item> listSpecialties() {
		return hospitalSearch.specialties();
	}

	@PostMapping("/applications")
	@ResponseStatus(HttpStatus.CREATED)
	public Id submitHospitalApplication(@Valid @RequestBody Application input) {
		return hospitalApplication.submit(input);
	}

	@GetMapping("/hospitals/{id}")
	public HospitalView hospital(@PathVariable Long id) {
		return hospitalSearch.detail(id);
	}
}
