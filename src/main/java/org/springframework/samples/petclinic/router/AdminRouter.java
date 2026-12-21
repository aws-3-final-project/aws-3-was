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
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@RequiresRole(UserRole.ADMIN)
public class AdminRouter {
	private final AdminApplicationFacade adminApplication;
	private final AdminAccountFacade adminAccount;
	private final AdminMasterDataFacade adminMasterData;
	private final AdminDashboardFacade adminDashboard;

	@GetMapping("/applications")
	public List<ApplicationView> listAdminApplication(@RequestAttribute("actor") CurrentUser actor) {
		return adminApplication.list(actor);
	}

	@PostMapping("/applications/{id}/approve")
	@ResponseStatus(HttpStatus.CREATED)
	public Id approveAdminApplication(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Credentials input) {
		return adminApplication.approve(actor, id, input);
	}

	@PostMapping("/applications/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void rejectAdminApplication(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id) {
		adminApplication.reject(actor, id);
	}

	@PatchMapping("/accounts/{id}/status")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void changeAdminAccount(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Status input) {
		adminAccount.change(actor, id, input);
	}

	@PostMapping("/specialties")
	@ResponseStatus(HttpStatus.CREATED)
	public Id createSpecialtyAdminMasterData(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody Name input) {
		return adminMasterData.createSpecialty(actor, input);
	}

	@PutMapping("/specialties/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void renameSpecialtyAdminMasterData(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Name input) {
		adminMasterData.renameSpecialty(actor, id, input);
	}

	@PostMapping("/types")
	@ResponseStatus(HttpStatus.CREATED)
	public Id createPetTypeAdminMasterData(@RequestAttribute("actor") CurrentUser actor, @Valid @RequestBody Name input) {
		return adminMasterData.createPetType(actor, input);
	}

	@PutMapping("/types/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void renamePetTypeAdminMasterData(@RequestAttribute("actor") CurrentUser actor, @PathVariable Long id, @Valid @RequestBody Name input) {
		adminMasterData.renamePetType(actor, id, input);
	}

	@GetMapping("/dashboard")
	public Dashboard summaryAdminDashboard(@RequestAttribute("actor") CurrentUser actor) {
		return adminDashboard.summary(actor);
	}

	@GetMapping("/accounts")
	public List<AccountView> accounts(@RequestAttribute("actor") CurrentUser actor,
			@RequestParam(defaultValue = "0") Long after) {
		return adminAccount.list(actor, after);
	}

	@GetMapping("/types")
	public List<Item> types(@RequestAttribute("actor") CurrentUser actor) {
		return adminMasterData.types(actor);
	}

	@GetMapping("/specialties")
	public List<Item> specialties(@RequestAttribute("actor") CurrentUser actor) {
		return adminMasterData.specialties(actor);
	}
}
