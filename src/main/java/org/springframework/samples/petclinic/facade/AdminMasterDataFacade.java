package org.springframework.samples.petclinic.facade;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminMasterDataFacade {
	private final SpecialtyService specialties;
	private final PetTypeService types;

	@Transactional
	public Id createSpecialty(CurrentUser actor, Name input) {
		actor.require(UserRole.ADMIN);
		return new Id(specialties.save(new Specialty(input.name())).getId());
	}

	@Transactional
	public void renameSpecialty(CurrentUser actor, Long id, Name input) {
		actor.require(UserRole.ADMIN);
		specialties.findById(id).rename(input.name());
	}

	@Transactional
	public Id createPetType(CurrentUser actor, Name input) {
		actor.require(UserRole.ADMIN);
		return new Id(types.save(new PetType(input.name())).getId());
	}

	@Transactional
	public void renamePetType(CurrentUser actor, Long id, Name input) {
		actor.require(UserRole.ADMIN);
		types.findById(id).rename(input.name());
	}

	public List<Item> types(CurrentUser actor) {
		actor.require(UserRole.ADMIN);
		return types.findAllByOrderByName().stream().map(item -> new Item(item.getId(), item.getName())).toList();
	}

	public List<Item> specialties(CurrentUser actor) {
		actor.require(UserRole.ADMIN);
		return specialties.findAllByOrderByName().stream().map(item -> new Item(item.getId(), item.getName())).toList();
	}
}
