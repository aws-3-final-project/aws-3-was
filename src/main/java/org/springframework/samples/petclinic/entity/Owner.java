package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "owners")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Owner extends BaseEntity {
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, unique = true)
	private User user;

	@Column(name = "name_encrypted", nullable = false, length = 512)
	private byte[] nameEncrypted;

	@Column(name = "phone_encrypted", nullable = false, length = 256)
	private byte[] phoneEncrypted;

	@org.hibernate.annotations.JdbcTypeCode(java.sql.Types.BINARY)
	@Column(name = "phone_hash", nullable = false, length = 32)
	private byte[] phoneHash;

	public Owner(User user, byte[] nameEncrypted, byte[] phoneEncrypted, byte[] phoneHash) {
		this.user = user;
		this.nameEncrypted = nameEncrypted;
		this.phoneEncrypted = phoneEncrypted;
		this.phoneHash = phoneHash;
	}
}
