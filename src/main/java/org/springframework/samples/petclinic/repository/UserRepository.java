package org.springframework.samples.petclinic.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.samples.petclinic.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByLoginId(String loginId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<User> findLockedById(Long id);

	List<User> findTop100ByIdGreaterThanOrderById(Long after);

	Optional<User> findByIdAndHospitalId(Long id, Long hospitalId);

	// Recheck the current row even if the transaction read an earlier ACTIVE snapshot.
	@Modifying
	@Query("update User u set u.lastLoginAt = :time where u.id = :id and u.status = ACTIVE and u.sessionVersion = :version")
	int recordActiveLogin(Long id, long version, LocalDateTime time);
}
