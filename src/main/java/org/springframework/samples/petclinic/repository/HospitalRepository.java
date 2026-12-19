package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.Hospital;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface HospitalRepository extends JpaRepository<Hospital, Long> {

	Optional<Hospital> findById(Long id);

	List<Hospital> findByNameContainingOrderByName(String name);
}
