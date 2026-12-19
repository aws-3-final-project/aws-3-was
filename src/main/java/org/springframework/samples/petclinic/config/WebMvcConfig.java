package org.springframework.samples.petclinic.config;

import org.springframework.samples.petclinic.security.AccessInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebMvcConfig implements WebMvcConfigurer {

	private final AccessInterceptor access;

	private final RequestLoggingInterceptor requestLoggingInterceptor;

	WebMvcConfig(RequestLoggingInterceptor requestLoggingInterceptor, AccessInterceptor access) {
		this.access = access;
		this.requestLoggingInterceptor = requestLoggingInterceptor;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(this.requestLoggingInterceptor).addPathPatterns("/api/**");
		registry.addInterceptor(access);
	}

}
