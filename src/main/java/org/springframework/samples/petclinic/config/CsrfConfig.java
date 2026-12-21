package org.springframework.samples.petclinic.config;

import java.util.function.Supplier;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.util.StringUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

@Configuration
class CsrfConfig {
	@Bean
	CsrfFilter csrfFilter() {
		var repository = new HttpSessionCsrfTokenRepository();
		var filter = new CsrfFilter(repository);
		filter.setRequestHandler(new HeaderOnlyHandler());
		filter.setAccessDeniedHandler((request, response, error) -> {
			response.setStatus(403);
			response.setContentType("application/problem+json");
			response.getWriter().write("""
					{"status":403,"title":"Invalid CSRF token"}
					""");
		});
		return filter;
	}

	private static final class HeaderOnlyHandler implements CsrfTokenRequestHandler {
		private final XorCsrfTokenRequestAttributeHandler delegate = new XorCsrfTokenRequestAttributeHandler();

		@Override
		public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> token) {
			delegate.handle(request, response, token);
		}

		@Override
		public @Nullable String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken token) {
			// Prevent the default fallback to a query string or form parameter.
			if (!StringUtils.hasText(request.getHeader(token.getHeaderName()))) {
				return null;
			}
			return delegate.resolveCsrfTokenValue(request, token);
		}
	}
}
