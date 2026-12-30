package org.springframework.samples.petclinic.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.zaxxer.hikari.HikariCredentialsProvider;
import com.zaxxer.hikari.util.Credentials;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

// Read a single projected Secret revision per physical connection, including after a symlink swap.
final class DatabaseSecretFile implements HikariCredentialsProvider {
	private static final JsonMapper JSON = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
			.build();
	private final Path path;

	DatabaseSecretFile(String file) {
		path = Path.of(file);
		if (!path.isAbsolute()) {
			throw new IllegalArgumentException("DB_CREDENTIALS_FILE must be an absolute path");
		}
	}

	@Override
	public Credentials getCredentials() {
		try (var input = Files.newInputStream(path)) {
			var secret = JSON.readTree(input);
			if (secret == null || !secret.isObject()) {
				throw new IllegalStateException("Expected a JSON object in DB_CREDENTIALS_FILE");
			}
			var username = secret.path("username");
			var password = secret.path("password");
			if (username.isString() && "vitapet".equals(username.stringValue())
					&& password.isString() && StringUtils.hasText(password.stringValue())) {
				return Credentials.of(username.stringValue(), password.stringValue());
			}
		}
		catch (IOException | JacksonException ignored) {
			// Parse exceptions can include the contents of the Secret.
		}
		throw new IllegalStateException("Cannot read valid username and password from DB_CREDENTIALS_FILE");
	}
}
