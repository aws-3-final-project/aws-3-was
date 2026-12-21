package org.springframework.samples.petclinic.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.stream.Stream;
import org.springframework.samples.petclinic.config.AppointmentHours;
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
	private final AppointmentHours hours;
	private final Clock clock;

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
		if (!time.isAfter(LocalDateTime.now(clock))) {
			throw new ApiValidationException("scheduledAt", "Future", "예약 시각은 현재 시각 이후여야 합니다");
		}
		if (!AppointmentHours.aligned(time.toLocalTime())) {
			throw new ApiValidationException("scheduledAt", "appointment.notOnSlot", "예약은 정각 또는 30분에만 가능합니다");
		}
		if (!hours.contains(time.toLocalTime())) {
			throw new ApiValidationException("scheduledAt", "appointment.outsideBusinessHours",
					"예약 시작 시각은 %s 이상 %s 미만이어야 합니다".formatted(hours.openTime(), hours.closeTime()));
		}
		if (repository.occupied(petId, vetId, time, excludeId)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Appointment slot unavailable");
		}
	}

	public List<LocalDateTime> availableSlots(Long petId, Long vetId, LocalDate date) {
		LocalDateTime start = date.atTime(hours.openTime());
		LocalDateTime end = date.atTime(hours.closeTime());
		LocalDateTime now = LocalDateTime.now(clock);
		if (date.isBefore(now.toLocalDate())) {
			throw new ApiValidationException("date", "FutureOrPresent", "예약 조회는 오늘부터 가능합니다");
		}
		var busy = new HashSet<>(repository.occupiedTimes(petId, vetId, start, end));
		return Stream.iterate(start, time -> time.isBefore(end), time -> time.plusMinutes(AppointmentHours.SLOT_MINUTES))
				.filter(time -> time.isAfter(now) && !busy.contains(time)).toList();
	}
}
