package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "medical_records")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MedicalRecord extends BaseEntity {
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "appointment_id", nullable = false, unique = true)
	private Appointment appointment;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "vet_id", nullable = false)
	private Vet vet;

	@Column(name = "diagnosis_encrypted", nullable = false, columnDefinition = "MEDIUMBLOB")
	private byte[] diagnosisEncrypted;

	@Column(name = "prescription_encrypted", columnDefinition = "MEDIUMBLOB")
	private byte[] prescriptionEncrypted;

	@ColumnDefault("CURRENT_TIMESTAMP(6)")
	@Column(name = "recorded_at", nullable = false, insertable = false, updatable = false)
	private LocalDateTime recordedAt;

	public MedicalRecord(Appointment appointment, Vet vet, byte[] diagnosisEncrypted, byte[] prescriptionEncrypted) {
		this.appointment = appointment;
		this.vet = vet;
		this.diagnosisEncrypted = diagnosisEncrypted;
		this.prescriptionEncrypted = prescriptionEncrypted;
	}
}
