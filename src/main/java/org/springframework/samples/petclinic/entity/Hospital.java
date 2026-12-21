package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "hospitals")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Hospital extends BaseEntity {
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "application_id", nullable = false, unique = true)
	private HospitalApplication application;

	@Column(name = "name", nullable = false, length = 150)
	private String name;

	@Column(name = "address", nullable = false, length = 255)
	private String address;

	@Column(name = "phone", nullable = false, length = 30)
	private String phone;

	public Hospital(HospitalApplication application, String name, String address, String phone) {
		this.application = application;
		this.name = name;
		this.address = address;
		this.phone = phone;
	}

	public void update(String name, String address, String phone) {
		this.name = name;
		this.address = address;
		this.phone = phone;
	}
}
