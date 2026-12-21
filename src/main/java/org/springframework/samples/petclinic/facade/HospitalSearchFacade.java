package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.samples.petclinic.service.*;
import org.springframework.samples.petclinic.entity.*;
import org.springframework.samples.petclinic.dto.Requests.*;
import org.springframework.samples.petclinic.dto.Views.*;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HospitalSearchFacade {
	private final HospitalService hospitals;
	private final VetService vets;
	private final SpecialtyService specialties;

	public List<HospitalView> search(String name, Long specialtyId) {
		return hospitals.search(name, specialtyId).stream().map(HospitalView::of).toList();
	}

	public List<VetView> staff(Long hospitalId, String name) {
		return vets.findByHospitalIdAndUserStatusAndNameContaining(hospitalId, UserStatus.ACTIVE, name).stream().map(VetView::of).toList();
	}

	public List<Item> specialties() {
		return specialties.findAllByOrderByName().stream().map(s -> new Item(s.getId(), s.getName())).toList();
	}

	public HospitalView detail(Long id) {
		return HospitalView.of(hospitals.findById(id));
	}
}
