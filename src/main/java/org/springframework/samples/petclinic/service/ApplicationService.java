package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.HospitalApplication;
import java.util.List;
import org.springframework.samples.petclinic.repository.ApplicationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class ApplicationService {
	private final ApplicationRepository repository;

	public List<HospitalApplication> findAllByOrderByIdDesc() {
		return repository.findAllByOrderByIdDesc();
	}

	public HospitalApplication findLockedById(Long id) {
		return repository.findLockedById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Application not found"));
	}

	public HospitalApplication save(HospitalApplication entity) {
		return repository.save(entity);
	}
}
