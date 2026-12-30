package org.springframework.samples.petclinic.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLTransientConnectionException;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.mysql.MySQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseSecretFileTest {
	@ParameterizedTest
	@ValueSource(strings = {"", "null", "{}", "[]", "{\"username\":\"vitapet\"}", "{\"password\":\"secret\"}",
			"{\"username\":\"different\",\"password\":\"secret\"}", "{\"username\":\"vitapet\",\"password\":123}",
			"{\"username\":\"vitapet\",\"password\":\"  \"}", "{\"username\":\"vitapet\",\"password\":\"secret\"} {}",
			"{\"username\":\"vitapet\",\"password\":\"secret\",\"password\":\"other\"}"})
	void rejectsInvalidSecretWithoutExposingContents(String json, @TempDir Path dir) throws Exception {
		var file = Files.writeString(dir.resolve("credentials.json"), json);
		assertThatThrownBy(new DatabaseSecretFile(file.toString())::getCredentials)
				.hasMessageContaining("DB_CREDENTIALS_FILE").hasMessageNotContaining("secret").hasNoCause();
	}

	@Test
	void rotatesPasswordWithoutInterruptingBorrowedConnection(@TempDir Path dir) throws Exception {
		try (var mysql = new MySQLContainer("mysql:8.4").withUsername("vitapet").withPassword("first");
				var pool = new HikariDataSource()) {
			mysql.start();
			var file = dir.resolve("db.json");
			Files.writeString(file, """
					{"username":"vitapet","password":"first"}
					""");
			pool.setJdbcUrl(mysql.getJdbcUrl());
			pool.setCredentialsProvider(new DatabaseSecretFile(file.toString()));
			pool.setMaximumPoolSize(2);
			pool.setMinimumIdle(0);
			pool.setConnectionTimeout(5000);
			try (var original = pool.getConnection(); var statement = original.createStatement()) {
				statement.execute("ALTER USER USER() IDENTIFIED BY 'second'");
				// Until ESO publishes the new revision, the old password cannot open a new connection.
				pool.setConnectionTimeout(1000);
				assertThatThrownBy(pool::getConnection).isInstanceOf(SQLTransientConnectionException.class);
				assertThat(original.isValid(2)).isTrue();
				pool.setConnectionTimeout(5000);
				var replacement = Files.writeString(dir.resolve("next.json"), """
						{"username":"vitapet","password":"second"}
						""");
				Files.move(replacement, file, StandardCopyOption.ATOMIC_MOVE);
				try (var fresh = pool.getConnection()) {
					assertThat(fresh.isValid(2)).isTrue();
					assertThat(original.isValid(2)).isTrue();
				}
			}
		}
	}
}
