package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.dto.Requests.CustomerProfile;
import org.springframework.samples.petclinic.entity.Owner;
import org.springframework.samples.petclinic.security.FieldCrypto;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class OwnerProfileCodec {
	private static final String NAME = "owners.name";
	private static final String PHONE = "owners.phone";
	private final FieldCrypto crypto;

	Owner.EncryptedProfile encrypt(String name, String phone) {
		return new Owner.EncryptedProfile(crypto.encrypt(NAME, name), crypto.encrypt(PHONE, phone), crypto.phoneHash(phone));
	}

	CustomerProfile decrypt(Owner owner) {
		return new CustomerProfile(crypto.decrypt(NAME, owner.getNameEncrypted()),
				crypto.decrypt(PHONE, owner.getPhoneEncrypted()));
	}
}
