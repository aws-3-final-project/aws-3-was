package org.springframework.samples.petclinic.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FieldCrypto {
	private final SecureRandom random = new SecureRandom();
	private final SecretKeySpec aes;
	private final SecretKeySpec hmac;

	public FieldCrypto(@Value("${vitapet.encryption-key}") String encryptionKey,
			@Value("${vitapet.phone-key}") String phoneKey) {
		byte[] a = Base64.getDecoder().decode(encryptionKey);
		byte[] b = Base64.getDecoder().decode(phoneKey);
		if (a.length != 32 || b.length != 32 || Arrays.equals(a, b)) {
			throw new IllegalArgumentException("Two distinct 32-byte keys required");
		}
		aes = new SecretKeySpec(a, "AES");
		hmac = new SecretKeySpec(b, "HmacSHA256");
	}

	// 12-byte nonce followed by ciphertext and a 16-byte authentication tag.
	public byte[] encrypt(String field, String value) {
		byte[] iv = new byte[12];
		random.nextBytes(iv);
		byte[] encrypted = process(Cipher.ENCRYPT_MODE, field, iv, value.getBytes(StandardCharsets.UTF_8));
		return ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
	}

	public String decrypt(String field, byte[] value) {
		return new String(process(Cipher.DECRYPT_MODE, field, Arrays.copyOf(value, 12),
				Arrays.copyOfRange(value, 12, value.length)), StandardCharsets.UTF_8);
	}

	private byte[] process(int mode, String field, byte[] iv, byte[] input) {
		try {
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(mode, aes, new GCMParameterSpec(128, iv));
			cipher.updateAAD(field.getBytes(StandardCharsets.UTF_8));
			return cipher.doFinal(input);
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("Field encryption or authentication failed", e);
		}
	}

	public byte[] phoneHash(String phone) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(hmac);
			return mac.doFinal(phone.replaceAll("[^0-9]", "").getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}
}
