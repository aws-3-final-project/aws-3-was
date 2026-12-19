package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.PetType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PetTypeRepository extends JpaRepository<PetType, Long> {

	List<PetType> findAllByOrderByName();

	Optional<PetType> findById(Long id);
}
