package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.Specialty;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SpecialtyRepository extends JpaRepository<Specialty, Long> {

	List<Specialty> findAllByOrderByName();

	Optional<Specialty> findById(Long id);

	List<Specialty> findByIdIn(Set<Long> ids);
}
