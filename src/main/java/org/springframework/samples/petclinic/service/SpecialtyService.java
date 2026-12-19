package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.Specialty;
import java.util.List;
import java.util.Set;
import org.springframework.samples.petclinic.repository.SpecialtyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class SpecialtyService {
	private final SpecialtyRepository repository;

	public List<Specialty> findAllByOrderByName() {
		return repository.findAllByOrderByName();
	}

	public Specialty findById(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Specialty not found"));
	}

	public List<Specialty> findByIdIn(Set<Long> ids) {
		return repository.findByIdIn(ids);
	}

	public Specialty save(Specialty entity) {
		return repository.save(entity);
	}
}
