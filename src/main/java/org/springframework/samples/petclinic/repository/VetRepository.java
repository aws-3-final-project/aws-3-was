package org.springframework.samples.petclinic.repository;

import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.samples.petclinic.entity.Vet;
import org.springframework.samples.petclinic.entity.UserStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface VetRepository extends JpaRepository<Vet, Long> {

	List<Vet> findByHospitalId(Long hospitalId);

	Optional<Vet> findByIdAndHospitalId(Long id, Long hospitalId);

	List<Vet> findByHospitalIdAndUserStatusAndNameContaining(Long hospitalId, UserStatus status, String name);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select v from Vet v join fetch v.user
			where v.id = :id and v.hospital.id = :hospitalId
			""")
	Optional<Vet> lockForBooking(Long id, Long hospitalId);
}
