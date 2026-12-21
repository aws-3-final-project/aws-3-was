package org.springframework.samples.petclinic.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
public class SessionIdentity {
	private static final String KEY = SessionIdentity.class.getName();
	private static final String VERSION = KEY + ".version";
	private final HttpServletRequest request;
	private final FindByIndexNameSessionRepository<? extends Session> sessions;

	public void startAfterCommit(CurrentUser actor, long version) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				end();
				HttpSession session = request.getSession(true);
				session.setAttribute(KEY, actor);
				session.setAttribute(VERSION, version);
				session.setAttribute(FindByIndexNameSessionRepository.PRINCIPAL_NAME_INDEX_NAME, actor.userId().toString());
			}
		});
	}

	public void revokeAfterCommit(Long userId, long previousVersion) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				try {
					revokeThrough(userId, previousVersion);
				}
				catch (RedisConnectionFailureException | QueryTimeoutException transientFailure) {
					// Retry only the idempotent cleanup. The database transaction has committed.
					revokeThrough(userId, previousVersion);
				}
			}
		});
	}

	// A delayed cleanup or a stale browser must never delete a newer login.
	private void revokeThrough(Long userId, long version) {
		revokeMatching(userId, candidate -> {
			Long issuedVersion = candidate.getAttribute(VERSION);
			return issuedVersion == null || issuedVersion <= version;
		});
	}

	public void revokeStale(CurrentUser stale, long version) {
		// Direct role/hospital edits may not have incremented the version.
		revokeMatching(stale.userId(), candidate -> {
			Long issuedVersion = candidate.getAttribute(VERSION);
			return issuedVersion == null || issuedVersion < version
					|| (issuedVersion == version && stale.equals(candidate.getAttribute(KEY)));
		});
	}

	private void revokeMatching(Long userId, Predicate<Session> matches) {
		sessions.findByPrincipalName(userId.toString()).forEach((id, candidate) -> {
			if (matches.test(candidate)) {
				sessions.deleteById(id);
			}
		});
	}

	public @Nullable Long getVersion() {
		HttpSession session = request.getSession(false);
		return session == null ? null : (Long) session.getAttribute(VERSION);
	}

	public void revokeAll(Long userId) {
		revokeMatching(userId, candidate -> true);
	}

	public void end() {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}

	public @Nullable CurrentUser getCurrentUser() {
		HttpSession session = request.getSession(false);
		if (session == null || !(session.getAttribute(KEY) instanceof CurrentUser actor)) {
			return null;
		}
		return actor;
	}
}
