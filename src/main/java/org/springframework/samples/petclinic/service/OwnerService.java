package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.Owner;
import org.springframework.samples.petclinic.repository.OwnerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class OwnerService {
	private final OwnerRepository repository;

	public Owner findByUserId(Long userId) {
		return repository.findByUserId(userId)
				.orElseThrow(() -> new ResourceNotFoundException("Owner not found"));
	}

	public Owner save(Owner entity) {
		return repository.save(entity);
	}
}
