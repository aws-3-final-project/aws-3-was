package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.Owner;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface OwnerRepository extends JpaRepository<Owner, Long> {

	Optional<Owner> findByUserId(Long userId);
}
