package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.Hospital;
import java.util.List;
import org.springframework.samples.petclinic.repository.HospitalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class HospitalService {
	private final HospitalRepository repository;

	public Hospital findById(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Hospital not found"));
	}

	public List<Hospital> findByNameContainingOrderByName(String name) {
		return repository.findByNameContainingOrderByName(name);
	}

	public Hospital save(Hospital entity) {
		return repository.save(entity);
	}

	public long count() {
		return repository.count();
	}
}
