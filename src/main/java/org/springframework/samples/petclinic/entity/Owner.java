package org.springframework.samples.petclinic.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "owners", indexes = @Index(name = "ix_owners_phone_hash", columnList = "phone_hash"))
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
	@Column(name = "phone_hash", nullable = false, length = 32,
			comment = "HMAC-SHA-256 of normalized phone, separate key")
	private byte[] phoneHash;

	public record EncryptedProfile(byte[] nameEncrypted, byte[] phoneEncrypted, byte[] phoneHash) {}

	public Owner(User user, EncryptedProfile profile) {
		this.user = user;
		updateProfile(profile);
	}

	public void updateProfile(EncryptedProfile profile) {
		this.nameEncrypted = profile.nameEncrypted();
		this.phoneEncrypted = profile.phoneEncrypted();
		this.phoneHash = profile.phoneHash();
	}
}
