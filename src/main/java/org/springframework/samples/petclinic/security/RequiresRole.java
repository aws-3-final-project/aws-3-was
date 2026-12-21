package org.springframework.samples.petclinic.security;

import java.lang.annotation.*;
import org.springframework.samples.petclinic.entity.UserRole;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface RequiresRole {
	UserRole value();
}
