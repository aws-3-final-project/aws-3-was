package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.MedicalRecord;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalRecordRepository extends JpaRepository<MedicalRecord, Long> {

	List<MedicalRecord> findByAppointmentPetIdAndAppointmentPetOwnerUserIdOrderByRecordedAtDesc(Long petId, Long userId);
}
