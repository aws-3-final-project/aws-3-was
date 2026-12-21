package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "hospital_applications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HospitalApplication extends BaseEntity {
	@Column(name = "hospital_name", nullable = false, length = 150)
	private String hospitalName;

	@Column(name = "address", nullable = false, length = 255)
	private String address;

	@Column(name = "phone", nullable = false, length = 30)
	private String phone;

	@Column(name = "applicant_phone_encrypted", nullable = false, length = 256)
	private byte[] applicantPhoneEncrypted;

	@Enumerated(EnumType.STRING)
	@ColumnDefault("'PENDING'")
	@Column(name = "status", nullable = false, columnDefinition = "enum('PENDING','APPROVED','REJECTED')")
	private ApplicationStatus status = ApplicationStatus.PENDING;

	@ColumnDefault("CURRENT_TIMESTAMP(6)")
	@Column(name = "submitted_at", nullable = false, insertable = false, updatable = false)
	private LocalDateTime submittedAt;

	public HospitalApplication(String hospitalName, String address, String phone, byte[] applicantPhoneEncrypted) {
		this.hospitalName = hospitalName;
		this.address = address;
		this.phone = phone;
		this.applicantPhoneEncrypted = applicantPhoneEncrypted;
	}

	public void decide(ApplicationStatus decision) {
		status = decision;
	}
}
