package org.springframework.samples.petclinic.config;

import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.Assert;

@Configuration(proxyBeanMethods = false)
@Profile("aks")
class AksDatabaseConfiguration {
	@Bean
	HibernatePropertiesCustomizer validateRestoredDatabase() {
		return settings -> {
			// Native JPA schema actions otherwise take precedence over Spring Boot's ddl-auto.
			Assert.state(!settings.containsKey("jakarta.persistence.schema-generation.database.action")
					&& !settings.containsKey("javax.persistence.schema-generation.database.action"),
					"AKS does not accept JPA schema generation overrides");
			settings.put("hibernate.hbm2ddl.auto", "validate");
		};
	}

	@Bean
	RequiredUniqueKeys restoredUniqueKeys(JdbcTemplate jdbc) {
		return new RequiredUniqueKeys(jdbc);
	}
}
