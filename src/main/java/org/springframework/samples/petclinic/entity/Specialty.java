package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "specialties")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Specialty extends BaseEntity {
	@Column(name = "name", nullable = false, length = 100, unique = true)
	private String name;

	public Specialty(String name) {
		this.name = name;
	}

	public void rename(String name) {
		this.name = name;
	}
}
