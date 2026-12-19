package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import org.springframework.samples.petclinic.security.FieldCrypto;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MedicalRecordWriteFacade {
	private final AppointmentService appointments;
	private final MedicalRecordService records;
	private final FieldCrypto crypto;

	@Transactional
	public Id write(CurrentUser actor, Long id, Treatment input) {
		actor.require(UserRole.VET);
		Appointment a = appointments.lockByIdAndHospitalIdAndVetUserId(id, actor.hospitalId(), actor.userId());
		Rules.assignedTo(a, actor);
		Rules.require(a.getStatus() == AppointmentStatus.APPROVED);
		MedicalRecord record = records.saveAndFlush(new MedicalRecord(a, a.getVet(),
				crypto.encrypt("records.diagnosis", input.diagnosis()),
				input.prescription() == null ? null : crypto.encrypt("records.prescription", input.prescription())));
		a.changeStatus(AppointmentStatus.COMPLETED);
		return new Id(record.getId());
	}
}
