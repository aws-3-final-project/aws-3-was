package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDate;

@Entity
@Table(name = "pets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pet extends BaseEntity {
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "owner_id", nullable = false)
	private Owner owner;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "type_id", nullable = false)
	private PetType type;

	@Column(name = "name", nullable = false, length = 100)
	private String name;

	@Column(name = "birth_date", nullable = false)
	private LocalDate birthDate;

	public Pet(Owner owner, PetType type, String name, LocalDate birthDate) {
		this.owner = owner;
		this.type = type;
		this.name = name;
		this.birthDate = birthDate;
	}

	public void update(PetType type, String name, LocalDate birthDate) {
		this.type = type;
		this.name = name;
		this.birthDate = birthDate;
	}

	public Long ownerUserId() {
		return owner.getUser().getId();
	}
}
