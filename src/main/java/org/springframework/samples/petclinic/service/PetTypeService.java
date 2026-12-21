package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.PetType;
import java.util.List;
import org.springframework.samples.petclinic.repository.PetTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class PetTypeService {
	private final PetTypeRepository repository;

	public List<PetType> findAllByOrderByName() {
		return repository.findAllByOrderByName();
	}

	public PetType findById(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("PetType not found"));
	}

	public PetType save(PetType entity) {
		return repository.save(entity);
	}
}
