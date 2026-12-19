package org.springframework.samples.petclinic.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.*;

@Component
public class AccessInterceptor implements HandlerInterceptor {
	private final CurrentUserProvider provider;

	public AccessInterceptor(ObjectProvider<CurrentUserProvider> providers) {
		// No production identity source until session integration.
		provider = providers.getIfAvailable(() -> () -> null);
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		if (handler instanceof HandlerMethod method) {
			RequiresRole rule = method.getBeanType().getAnnotation(RequiresRole.class);
			if (rule != null) {
				CurrentUser user = provider.getCurrentUser();
				if (user == null) {
					throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
				}
				user.require(rule.value());
				request.setAttribute("actor", user);
			}
		}
		return true;
	}
}
