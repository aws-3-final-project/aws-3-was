package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "types")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PetType extends BaseEntity {
	@Column(name = "name", nullable = false, length = 100, unique = true)
	private String name;

	public PetType(String name) {
		this.name = name;
	}

	public void rename(String name) {
		this.name = name;
	}
}
