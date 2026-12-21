package org.springframework.samples.petclinic.security;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.*;

@Component
@RequiredArgsConstructor
public class AccessInterceptor implements HandlerInterceptor {
	private final CurrentUserProvider provider;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		response.setHeader("Cache-Control", "no-store");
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
