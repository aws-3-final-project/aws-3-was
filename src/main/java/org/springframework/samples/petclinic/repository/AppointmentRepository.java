package org.springframework.samples.petclinic.repository;

import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.Query;
import org.springframework.samples.petclinic.entity.Appointment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select a from Appointment a join fetch a.vet v join fetch v.user
			where a.id = :id and a.hospital.id = :hospitalId
			""")
	Optional<Appointment> findByIdAndHospitalId(Long id, Long hospitalId);

	List<Appointment> findByHospitalIdOrderByScheduledAt(Long hospitalId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Appointment> findByIdAndHospitalIdAndVetUserId(Long id, Long hospitalId, Long userId);

	List<Appointment> findByHospitalIdAndVetUserIdOrderByScheduledAt(Long hospitalId, Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Appointment> findByIdAndPetOwnerUserId(Long id, Long userId);

	List<Appointment> findByPetOwnerUserIdOrderByScheduledAt(Long userId);

	@Query("""
			select count(a) > 0 from Appointment a
			where a.scheduledAt = :time and a.status <> CANCELLED
			and (a.pet.id = :petId or a.vet.id = :vetId)
			and (:excludeId is null or a.id <> :excludeId)
			""")
	boolean occupied(Long petId, Long vetId, LocalDateTime time, Long excludeId);

	@Query("""
			select a.scheduledAt from Appointment a
			where a.scheduledAt >= :start and a.scheduledAt < :end and a.status <> CANCELLED
			and (a.pet.id = :petId or a.vet.id = :vetId)
			""")
	List<LocalDateTime> occupiedTimes(Long petId, Long vetId, LocalDateTime start, LocalDateTime end);
}
