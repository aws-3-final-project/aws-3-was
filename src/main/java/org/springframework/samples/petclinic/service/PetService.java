package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.Pet;
import java.util.List;
import org.springframework.samples.petclinic.repository.PetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class PetService {
	private final PetRepository repository;

	public Pet findByIdAndOwnerUserId(Long id, Long userId) {
		return repository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Pet not found"));
	}

	public List<Pet> findByOwnerUserId(Long userId) {
		return repository.findByOwnerUserId(userId);
	}

	public Pet save(Pet entity) {
		return repository.save(entity);
	}

	public void lockSchedule(Long id) {
		repository.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));
	}

	public List<Pet> findScheduledPets(Long hospitalId, Long userId) {
		return repository.findScheduledPets(hospitalId, userId);
	}
}
