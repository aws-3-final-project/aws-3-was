package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "appointments", indexes = {
		@Index(name = "fk_appointments_hospital", columnList = "hospital_id"),
		@Index(name = "fk_appointments_vet", columnList = "vet_id"),
		@Index(name = "fk_appointments_pet", columnList = "pet_id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Appointment extends BaseEntity {
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "hospital_id", nullable = false)
	private Hospital hospital;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "vet_id", nullable = false)
	private Vet vet;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pet_id", nullable = false)
	private Pet pet;

	@Column(name = "scheduled_at", nullable = false)
	private LocalDateTime scheduledAt;

	@Enumerated(EnumType.STRING)
	@ColumnDefault("'REQUESTED'")
	@Column(name = "status", nullable = false, columnDefinition = "enum('REQUESTED','APPROVED','COMPLETED','CANCELLED')")
	private AppointmentStatus status = AppointmentStatus.REQUESTED;

	public Appointment(Hospital hospital, Vet vet, Pet pet, LocalDateTime scheduledAt) {
		this.hospital = hospital;
		this.vet = vet;
		this.pet = pet;
		this.scheduledAt = scheduledAt;
	}

	public void changeStatus(AppointmentStatus status) {
		this.status = status;
	}

	public boolean isOpen() {
		return status == AppointmentStatus.REQUESTED || status == AppointmentStatus.APPROVED;
	}

	public void reschedule(LocalDateTime time) {
		if (!scheduledAt.equals(time)) {
			scheduledAt = time;
			status = AppointmentStatus.REQUESTED;
		}
	}
}
