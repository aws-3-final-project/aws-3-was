package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.Vet;
import org.springframework.samples.petclinic.entity.UserStatus;
import java.util.List;
import org.springframework.samples.petclinic.repository.VetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class VetService {
	private final VetRepository repository;

	public List<Vet> findByHospitalId(Long hospitalId) {
		return repository.findByHospitalId(hospitalId);
	}

	public Vet findByIdAndHospitalId(Long id, Long hospitalId) {
		return repository.findByIdAndHospitalId(id, hospitalId)
				.orElseThrow(() -> new ResourceNotFoundException("Vet not found"));
	}

	public List<Vet> findByHospitalIdAndUserStatusAndNameContaining(Long hospitalId, UserStatus status, String name) {
		return repository.findByHospitalIdAndUserStatusAndNameContaining(hospitalId, status, name);
	}

	public Vet save(Vet entity) {
		return repository.save(entity);
	}

	public Vet lockForBooking(Long id, Long hospitalId) {
		return repository.lockForBooking(id, hospitalId)
				.orElseThrow(() -> new ResourceNotFoundException("Vet not found"));
	}
}
