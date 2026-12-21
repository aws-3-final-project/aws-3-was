package org.springframework.samples.petclinic.dto;

import org.springframework.samples.petclinic.entity.*;
import java.time.*;
import java.util.List;

public final class Views {
	private Views() {}

	public record Id(Long id) {}

	public record Dashboard(long hospitals, long appointments, long users) {}

	public record Item(Long id, String name) {}

	public record ApplicationView(Long id, String name, String address, String phone, String applicantPhone,
			ApplicationStatus status) {}

	public record HospitalView(Long id, String name, String address, String phone) {
		public static HospitalView of(Hospital h) {
			return new HospitalView(h.getId(), h.getName(), h.getAddress(), h.getPhone());
		}
	}

	public record VetView(Long id, Long hospitalId, String name, List<Item> specialties) {
		public static VetView of(Vet v) {
			return new VetView(v.getId(), v.getHospital().getId(), v.getName(),
					v.getSpecialties().stream().map(s -> new Item(s.getId(), s.getName())).toList());
		}
	}

	public record PetView(Long id, String name, Item type, LocalDate birthDate) {
		public static PetView of(Pet p) {
			return new PetView(p.getId(), p.getName(), new Item(p.getType().getId(), p.getType().getName()), p.getBirthDate());
		}
	}

	public record AppointmentView(Long id, Long hospitalId, String hospitalName, Long vetId, String vetName, PetView pet,
			LocalDateTime scheduledAt, AppointmentStatus status) {
		public static AppointmentView of(Appointment a) {
			return of(a, PetView.of(a.getPet()));
		}

		public static AppointmentView of(Appointment a, PetView pet) {
			return new AppointmentView(a.getId(), a.getHospital().getId(), a.getHospital().getName(),
					a.getVet().getId(), a.getVet().getName(),
					pet, a.getScheduledAt(), a.getStatus());
		}
	}

	public record RecordView(Long appointmentId, Long hospitalId, String hospitalName, Long vetId, String vetName,
			String diagnosis, String prescription,
			LocalDateTime recordedAt) {}

	public record AccountView(Long id, String loginId, UserRole role, UserStatus status, Long hospitalId) {}
}
