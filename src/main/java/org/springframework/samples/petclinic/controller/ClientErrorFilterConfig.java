package org.springframework.samples.petclinic.controller;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.web.http.SessionRepositoryFilter;

@Configuration(proxyBeanMethods = false)
class ClientErrorFilterConfig {
	@Bean
	FilterRegistrationBean<Filter> clientErrorSessionGuard() {
		// Reject sessionless reports before CSRF validation can create a new anonymous session.
		Filter guard = (request, response, chain) -> {
			var http = (HttpServletRequest) request;
			if ("POST".equals(http.getMethod()) && http.getSession(false) == null) {
				var result = (HttpServletResponse) response;
				result.setHeader("Cache-Control", "no-store");
				result.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
				return;
			}
			chain.doFilter(request, response);
		};
		var registration = new FilterRegistrationBean<>(guard);
		registration.addUrlPatterns(ClientErrorController.PATH);
		registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER + 1);
		return registration;
	}
}
