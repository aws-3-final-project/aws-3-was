package org.springframework.samples.petclinic.facade;

import lombok.RequiredArgsConstructor;
import org.springframework.samples.petclinic.dto.Requests.CustomerProfile;
import org.springframework.samples.petclinic.security.CurrentUser;
import org.springframework.samples.petclinic.service.OwnerService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomerProfileFacade {
	private final OwnerService owners;
	private final OwnerProfileCodec profiles;

	@Transactional(readOnly = true)
	public CustomerProfile get(CurrentUser actor) {
		return profiles.decrypt(Rules.ownedProfile(owners, actor));
	}

	@Transactional
	public void update(CurrentUser actor, CustomerProfile input) {
		Rules.ownedProfile(owners, actor).updateProfile(profiles.encrypt(input.name(), input.phone()));
	}
}
