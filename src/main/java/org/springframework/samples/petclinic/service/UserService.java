package org.springframework.samples.petclinic.service;

import java.util.List;
import org.springframework.samples.petclinic.entity.User;
import org.springframework.samples.petclinic.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {
	private final UserRepository repository;

	public Optional<User> findByLoginId(String loginId) {
		return repository.findByLoginId(loginId);
	}

	public User findLockedById(Long id) {
		return repository.findLockedById(id)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}

	public long count() {
		return repository.count();
	}

	public User save(User entity) {
		return repository.save(entity);
	}

	public List<User> list(Long after) {
		return repository.findTop100ByIdGreaterThanOrderById(after);
	}

	public User findByIdAndHospitalId(Long id, Long hospitalId) {
		return repository.findByIdAndHospitalId(id, hospitalId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}
}
