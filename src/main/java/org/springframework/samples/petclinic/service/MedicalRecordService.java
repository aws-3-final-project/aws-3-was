package org.springframework.samples.petclinic.service;

import org.springframework.samples.petclinic.entity.MedicalRecord;
import java.util.List;
import org.springframework.samples.petclinic.repository.MedicalRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MedicalRecordService {
	private final MedicalRecordRepository repository;

	public List<MedicalRecord> findByAppointmentPetIdAndAppointmentPetOwnerUserIdOrderByRecordedAtDesc(Long petId, Long userId) {
		return repository.findByAppointmentPetIdAndAppointmentPetOwnerUserIdOrderByRecordedAtDesc(petId, userId);
	}

	public MedicalRecord saveAndFlush(MedicalRecord entity) {
		return repository.saveAndFlush(entity);
	}
}
