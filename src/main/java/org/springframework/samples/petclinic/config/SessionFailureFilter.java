package org.springframework.samples.petclinic.config;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.session.web.http.SessionRepositoryFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// CSRF reads and session persistence also run outside DispatcherServlet.
@Component
@Order(SessionRepositoryFilter.DEFAULT_ORDER - 1)
class SessionFailureFilter extends OncePerRequestFilter {
	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		try {
			chain.doFilter(request, response);
		}
		catch (ServletException | RuntimeException failure) {
			// DispatcherServlet may wrap a session read failure before the handler is selected.
			Throwable cause = failure instanceof ServletException ? failure.getCause() : failure;
			if (response.isCommitted() || !(cause instanceof RedisConnectionFailureException
					|| cause instanceof RedisSystemException || cause instanceof QueryTimeoutException)) {
				throw failure;
			}
			response.reset();
			response.setStatus(503);
			response.setHeader("Cache-Control", "no-store");
			response.setContentType("application/problem+json");
			response.getWriter().write("{\"status\":503,\"title\":\"Service Unavailable\"}");
		}
	}
}
