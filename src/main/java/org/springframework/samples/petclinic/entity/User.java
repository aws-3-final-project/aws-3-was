package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "users", check = {
		@CheckConstraint(name = "chk_users_withdrawal",
				constraint = "(status = 'WITHDRAWN') = (deleted_at IS NOT NULL)"),
		@CheckConstraint(name = "chk_users_hospital_role",
				constraint = "(role IN ('ADMIN', 'CUSTOMER') AND hospital_id IS NULL) "
						+ "OR (role IN ('HOSPITAL_MANAGER', 'VET') AND hospital_id IS NOT NULL)")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {
	@Column(name = "login_id", nullable = false, length = 100, unique = true)
	private String loginId;

	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(name = "role", nullable = false)
	private UserRole role;

	@ManyToOne(fetch = FetchType.LAZY, optional = true)
	@JoinColumn(name = "hospital_id", nullable = true)
	private Hospital hospital;

	@Enumerated(EnumType.STRING)
	@ColumnDefault("'ACTIVE'")
	@Column(name = "status", nullable = false)
	private UserStatus status = UserStatus.ACTIVE;

	@ColumnDefault("0")
	@Column(name = "session_version", nullable = false)
	private long sessionVersion;

	@ColumnDefault("CURRENT_TIMESTAMP(6)")
	@Column(name = "created_at", nullable = false, insertable = false, updatable = false)
	private LocalDateTime createdAt;

	@ColumnDefault("CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
	@Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
	private LocalDateTime updatedAt;

	@Column(name = "last_login_at")
	private LocalDateTime lastLoginAt;

	@Column(name = "deleted_at")
	private LocalDateTime deletedAt;

	public User(String loginId, String passwordHash, UserRole role, Hospital hospital) {
		this.loginId = loginId;
		this.passwordHash = passwordHash;
		this.role = role;
		this.hospital = hospital;
	}

	public boolean changeStatus(UserStatus status) {
		if (this.status == status) {
			return false;
		}
		this.status = status;
		sessionVersion++;
		deletedAt = status == UserStatus.WITHDRAWN ? LocalDateTime.now() : null;
		return true;
	}
}
