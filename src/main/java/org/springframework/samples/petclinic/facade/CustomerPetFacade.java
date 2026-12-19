package org.springframework.samples.petclinic.facade;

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
public class CustomerPetFacade {
	private final OwnerService owners;
	private final PetService pets;
	private final PetTypeService types;

	public List<Item> types(CurrentUser actor) {
		actor.require(UserRole.CUSTOMER);
		return types.findAllByOrderByName().stream().map(t -> new Item(t.getId(), t.getName())).toList();
	}

	public List<PetView> list(CurrentUser actor) {
		actor.require(UserRole.CUSTOMER);
		var results = pets.findByOwnerUserId(actor.userId());
		for (var pet : results) {
			Rules.scope(pet.ownerUserId(), actor.userId());
		}
		return results.stream().map(PetView::of).toList();
	}

	@Transactional
	public Id create(CurrentUser actor, PetInput input) {
		actor.require(UserRole.CUSTOMER);
		Owner owner = owners.findByUserId(actor.userId());
		Rules.scope(owner.getUser().getId(), actor.userId());
		return new Id(pets.save(new Pet(owner, types.findById(input.typeId()), input.name(), input.birthDate())).getId());
	}

	@Transactional
	public void update(CurrentUser actor, Long id, PetInput input) {
		actor.require(UserRole.CUSTOMER);
		Pet pet = pets.findByIdAndOwnerUserId(id, actor.userId());
		Rules.scope(pet.ownerUserId(), actor.userId());
		pet.update(types.findById(input.typeId()), input.name(), input.birthDate());
	}
}
