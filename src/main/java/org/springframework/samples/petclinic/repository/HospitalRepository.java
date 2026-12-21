package org.springframework.samples.petclinic.repository;

import org.springframework.samples.petclinic.entity.Hospital;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface HospitalRepository extends JpaRepository<Hospital, Long> {

	Optional<Hospital> findById(Long id);

	@Query("""
			select h from Hospital h
			where locate(:name, h.name) > 0
			  and (:specialtyId is null or exists (
				select 1 from Vet v join v.specialties s
				where v.hospital = h and v.user.status = ACTIVE and s.id = :specialtyId))
			order by h.name, h.id
			""")
	List<Hospital> search(String name, Long specialtyId);
}
