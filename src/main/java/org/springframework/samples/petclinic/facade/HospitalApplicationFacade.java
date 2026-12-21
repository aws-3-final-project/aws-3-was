package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import org.springframework.samples.petclinic.security.FieldCrypto;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HospitalApplicationFacade {
	private final ApplicationService applications;
	private final FieldCrypto crypto;

	@Transactional
	public Id submit(Application input) {
		Profile h = input.hospital();
		return new Id(applications.save(new HospitalApplication(h.name(), h.address(), h.phone(),
				crypto.encrypt("applications.phone", input.applicantPhone()))).getId());
	}
}
