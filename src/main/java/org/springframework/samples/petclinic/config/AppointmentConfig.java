package org.springframework.samples.petclinic.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppointmentHours.class)
class AppointmentConfig {
	@Bean
	Clock appointmentClock() {
		return Clock.system(ZoneId.of("Asia/Seoul"));
	}
}
