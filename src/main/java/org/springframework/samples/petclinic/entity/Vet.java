package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.util.Set;

@Entity
@Table(name = "vets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vet extends BaseEntity {
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "hospital_id", nullable = false)
	private Hospital hospital;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, unique = true)
	private User user;

	@Column(name = "name", nullable = false, length = 100)
	private String name;

	@ManyToMany
	@JoinTable(name = "vet_specialties", joinColumns = @JoinColumn(name = "vet_id"),
			inverseJoinColumns = @JoinColumn(name = "specialty_id"))
	private Set<Specialty> specialties;

	public Vet(Hospital hospital, User user, String name, Set<Specialty> specialties) {
		this.hospital = hospital;
		this.user = user;
		this.name = name;
		this.specialties = specialties;
	}

	public void update(String name, Set<Specialty> specialties) {
		this.name = name;
		this.specialties.clear();
		this.specialties.addAll(specialties);
	}
}
