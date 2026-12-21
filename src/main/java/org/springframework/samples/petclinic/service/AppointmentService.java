package org.springframework.samples.petclinic.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.stream.IntStream;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.samples.petclinic.exception.ApiValidationException;
import org.springframework.samples.petclinic.entity.Appointment;
import java.util.List;
import org.springframework.samples.petclinic.repository.AppointmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.samples.petclinic.exception.ResourceNotFoundException;

@Service
@RequiredArgsConstructor
public class AppointmentService {
	private final AppointmentRepository repository;

	public long count() {
		return repository.count();
	}

	public Appointment lockByIdAndHospitalId(Long id, Long hospitalId) {
		return repository.findByIdAndHospitalId(id, hospitalId)
				.orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
	}

	public List<Appointment> findByHospitalIdOrderByScheduledAt(Long hospitalId) {
		return repository.findByHospitalIdOrderByScheduledAt(hospitalId);
	}

	public Appointment lockByIdAndHospitalIdAndVetUserId(Long id, Long hospitalId, Long userId) {
		return repository.findByIdAndHospitalIdAndVetUserId(id, hospitalId, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
	}

	public List<Appointment> findByHospitalIdAndVetUserIdOrderByScheduledAt(Long hospitalId, Long userId) {
		return repository.findByHospitalIdAndVetUserIdOrderByScheduledAt(hospitalId, userId);
	}

	public Appointment lockByIdAndPetOwnerUserId(Long id, Long userId) {
		return repository.findByIdAndPetOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
	}

	public List<Appointment> findByPetOwnerUserIdOrderByScheduledAt(Long userId) {
		return repository.findByPetOwnerUserIdOrderByScheduledAt(userId);
	}

	public Appointment save(Appointment entity) {
		return repository.save(entity);
	}

	public void checkSlot(Long petId, Long vetId, LocalDateTime time, Long excludeId) {
		if (time.getMinute() % 30 != 0 || time.getSecond() != 0 || time.getNano() != 0) {
			throw new ApiValidationException("scheduledAt", "appointment.notOnSlot", "예약은 정각 또는 30분에만 가능합니다");
		}
		if (repository.occupied(petId, vetId, time, excludeId)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Appointment slot unavailable");
		}
	}

	public List<LocalDateTime> availableSlots(Long petId, Long vetId, LocalDate date) {
		LocalDateTime start = date.atStartOfDay();
		LocalDateTime now = LocalDateTime.now();
		var busy = new HashSet<>(repository.occupiedTimes(petId, vetId, start, start.plusDays(1)));
		return IntStream.range(0, 48).mapToObj(i -> start.plusMinutes(i * 30L))
				.filter(time -> time.isAfter(now) && !busy.contains(time)).toList();
	}
}
