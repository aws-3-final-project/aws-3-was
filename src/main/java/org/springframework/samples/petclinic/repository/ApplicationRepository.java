package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.HospitalApplication;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface ApplicationRepository extends JpaRepository<HospitalApplication, Long> {

	List<HospitalApplication> findAllByOrderByIdDesc();

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<HospitalApplication> findLockedById(Long id);
}
