package org.springframework.samples.petclinic.config;

import java.util.Set;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

final class AksEnvironmentValidator {
	private static final String READINESS = "management.endpoint.health.group.readiness.";
	private static final Set<String> REQUIRED = Set.of("readinessState", "db", "redis");

	private AksEnvironmentValidator() {}

	static void validate(ConfigurableEnvironment env) {
		Assert.state(!env.matchesProfiles("mysql", "eks"), "Use aks without mysql or eks");
		for (String key : new String[]{"SPRING_DATA_REDIS_HOST", "SPRING_DATA_REDIS_PASSWORD", "VITAPET_SESSION_NAMESPACE"}) {
			Assert.state(StringUtils.hasText(env.getProperty(key)), "AKS requires " + key);
		}

		var binder = Binder.get(env);
		var included = binder.bind(READINESS + "include", Bindable.setOf(String.class)).orElse(Set.of());
		var excluded = binder.bind(READINESS + "exclude", Bindable.setOf(String.class)).orElse(Set.of());
		Assert.state(included.containsAll(REQUIRED) && !excluded.contains("*")
				&& REQUIRED.stream().noneMatch(excluded::contains), "AKS readiness requires readinessState,db,redis");
	}
}
