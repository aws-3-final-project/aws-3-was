package org.springframework.samples.petclinic.repository;

import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.samples.petclinic.entity.Pet;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PetRepository extends JpaRepository<Pet, Long> {

	Optional<Pet> findByIdAndOwnerUserId(Long id, Long userId);

	List<Pet> findByOwnerUserId(Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Pet> findLockedById(Long id);

	@Query("""
			select p from Pet p join fetch p.type
			where exists (select 1 from Appointment a where a.pet = p
				and a.hospital.id = :hospitalId and a.vet.user.id = :userId)
			""")
	List<Pet> findScheduledPets(Long hospitalId, Long userId);
}
