package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import java.util.List;
import org.springframework.samples.petclinic.security.FieldCrypto;
import org.springframework.samples.petclinic.security.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerRecordFacade {
	private final MedicalRecordService records;
	private final PetService pets;
	private final FieldCrypto crypto;

	public List<RecordView> list(CurrentUser actor, Long petId) {
		Rules.ownedPet(pets, actor, petId);
		return records.findByAppointmentPetIdAndAppointmentPetOwnerUserIdOrderByRecordedAtDesc(petId, actor.userId())
				.stream().map(r -> new RecordView(r.getAppointment().getId(),
						r.getAppointment().getHospital().getId(), r.getAppointment().getHospital().getName(),
						r.getVet().getId(), r.getVet().getName(),
						crypto.decrypt("records.diagnosis", r.getDiagnosisEncrypted()),
						r.getPrescriptionEncrypted() == null ? null :
								crypto.decrypt("records.prescription", r.getPrescriptionEncrypted()),
						r.getRecordedAt())).toList();
	}
}
