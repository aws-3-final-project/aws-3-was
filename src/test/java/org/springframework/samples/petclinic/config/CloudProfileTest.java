package org.springframework.samples.petclinic.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.samples.petclinic.security.FieldCrypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CloudProfileTest {
	private static final String HOST = "dr.mysql.database.azure.com";
	private static final String PASSWORD = "test-only!#?&=@";
	private final Map<String, Object> pod = new HashMap<>();

	@TempDir Path directory;

	@BeforeEach
	void databaseSettings() throws Exception {
		pod.put("DB_HOST", HOST);
		var file = Files.writeString(directory.resolve("credentials.json"), """
				{"username":"vitapet","password":"%s","host":"ignored.invalid","port":9999,"dbname":"ignored"}
				""".formatted(PASSWORD));
		pod.put("DB_CREDENTIALS_FILE", file.toString());
	}

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class))
			.withUserConfiguration(CloudDatabaseConfiguration.class, AksDatabaseConfiguration.class, FieldCrypto.class)
			.withPropertyValues("VITAPET_ENCRYPTION_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
					"VITAPET_PHONE_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
					"SPRING_DATA_REDIS_HOST=redis", "SPRING_DATA_REDIS_PASSWORD=test-password",
					"VITAPET_SESSION_NAMESPACE=vitapet:test:session");

	private ApplicationContextRunner aks() {
		return cloud("aks");
	}

	private ApplicationContextRunner cloud(String profiles) {
		return runner.withPropertyValues("spring.profiles.active=" + profiles)
				.withInitializer(context -> {
					String name = StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
					context.getEnvironment().getPropertySources().replace(name, new SystemEnvironmentPropertySource(name, pod));
				})
				.withBean(JdbcTemplate.class, () -> {
					var jdbc = mock(JdbcTemplate.class);
					when(jdbc.queryForList(anyString(), eq(String.class))).thenReturn(List.of("users.login_id",
							"hospitals.application_id", "owners.user_id", "vets.user_id", "specialties.name",
							"types.name", "medical_records.appointment_id"));
					return jdbc;
				});
	}

	@Test
	void aksUsesDirectMysqlAndChecksRestoredSchema() {
		aks().run(context -> {
			assertThat(context).hasNotFailed().hasSingleBean(RequiredUniqueKeys.class);
			var settings = new HashMap<String, Object>();
			settings.put("hibernate.hbm2ddl.auto", "create");
			context.getBean(HibernatePropertiesCustomizer.class).customize(settings);
			assertThat(settings).containsEntry("hibernate.hbm2ddl.auto", "validate");
			var pool = context.getBean(HikariDataSource.class);
			assertThat(pool.getJdbcUrl()).isEqualTo("jdbc:mysql://" + HOST + ":3306/vitapet");
			assertThat(pool.getDriverClassName()).isEqualTo("com.mysql.cj.jdbc.Driver");
			assertFileCredentials(pool);
			assertThat(pool.getMaximumPoolSize()).isEqualTo(5);
			assertThat(pool.getMinimumIdle()).isEqualTo(1);
			assertThat(pool.getDataSourceProperties()).containsEntry("sslMode", "VERIFY_IDENTITY")
					.containsOnlyKeys("sslMode", "connectTimeout", "socketTimeout");
			var env = context.getEnvironment();
			assertThat(env.getProperty("spring.data.redis.host")).isEqualTo("redis");
			assertThat(env.getProperty("spring.data.redis.password")).isEqualTo("test-password");
			assertThat(env.getProperty("spring.session.data.redis.namespace")).isEqualTo("vitapet:test:session");
			assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
		});
	}

	@ParameterizedTest
	@ValueSource(strings = {"spring.jpa.hibernate.ddl-auto=update", "spring.sql.init.mode=always",
			"spring.datasource.password=static", "spring.datasource.username=dradmin",
			"spring.datasource.url=jdbc:mysql://localhost:3306/vitapet",
			"spring.datasource.hikari.data-source-properties.sslMode=DISABLED",
			"SPRING_DATA_REDIS_PASSWORD=", "spring.profiles.active=mysql,aks", "spring.profiles.active=eks,aks",
			"spring.datasource.hikari.connection-init-sql=SELECT 1"})
	void rejectsUnsafeOverridesBeforeConnecting(String override) {
		aks().withPropertyValues(override).run(context -> assertThat(context).hasFailed());
	}

	@Test
	void acceptsCustomPoolLimit() {
		pod.put("DB_POOL_MAX_SIZE", "3");
		aks().run(context -> {
			var pool = context.getBean(HikariDataSource.class);
			assertThat(pool.getJdbcUrl()).isEqualTo("jdbc:mysql://" + HOST + ":3306/vitapet");
			assertThat(pool.getMaximumPoolSize()).isEqualTo(3);
		});
	}

	@ParameterizedTest
	@ValueSource(strings = {"DB_CREDENTIALS_FILE", "DB_HOST"})
	void requiresPodSettings(String key) {
		pod.remove(key);
		aks().run(context -> assertThat(context).hasFailed());
		pod.put(key, "  ");
		aks().run(context -> assertThat(context).hasFailed());
	}

	@ParameterizedTest
	@ValueSource(strings = {"proxy:6033", "host/db?x", "other.svc.cluster.local", "127.0.0.1", "p..svc", "-proxy"})
	void rejectsInvalidHost(String host) {
		pod.put("DB_HOST", host);
		aks().run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("Invalid DB_HOST"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "0", "-1", "3307", "65536", "tcp://proxy:6033", "6033/other"})
	void rejectsInvalidPort(String port) {
		pod.put("DB_PORT", port);
		aks().run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("Invalid DB_PORT"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"SPRING_DATASOURCE_USERNAME", "SPRING_DATASOURCE_PASSWORD", "SPRING_DATASOURCE_URL",
			"SPRING_DATASOURCE_DRIVER_CLASS_NAME", "SPRING_DATASOURCE_HIKARI_USERNAME", "SPRING_DATASOURCE_HIKARI_PASSWORD"})
	@ExtendWith(OutputCaptureExtension.class)
	void rejectsStaleHelmSettingsWithoutPrintingSecrets(String key, CapturedOutput output) {
		pod.put(key, "stale-value");
		aks().run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).isNotNull();
			assertThat(output.getAll()).doesNotContain(PASSWORD, "stale-value");
		});
	}

	@Test
	void rejectsZeroPoolSize() {
		pod.put("DB_POOL_MAX_SIZE", "0");
		aks().run(context -> assertThat(context).hasFailed());
	}

	@ParameterizedTest
	@ValueSource(strings = {"password", "user"})
	void rejectsJdbcCredentialOverrides(String key) {
		aks().withPropertyValues("spring.datasource.hikari.data-source-properties." + key + "=true")
				.run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("Unexpected cloud JDBC"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"readinessState,db", "readinessState,redis", "db,redis"})
	void rejectsIncompleteHelmReadiness(String include) {
		pod.put("MANAGEMENT_ENDPOINT_HEALTH_GROUP_READINESS_INCLUDE", include);
		aks().run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("AKS readiness requires"));
	}

	@Test
	void rejectsExcludedRedis() {
		aks().withPropertyValues("management.endpoint.health.group.readiness.exclude=redis")
				.run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("AKS readiness requires"));
	}

	@Test
	void localMysqlRemainsIndependent() {
		runner.withPropertyValues("spring.profiles.active=mysql").run(context -> {
			assertThat(context).hasNotFailed().doesNotHaveBean(CloudDatabaseConfiguration.class);
			assertThat(context.getBean(HikariDataSource.class).getJdbcUrl()).contains("localhost:3306/petclinic");
		});
	}

	@Test
	void rejectsRdsProxy() {
		pod.put("DB_HOST", "example.proxy-abcdef.ap-northeast-2.rds.amazonaws.com");
		cloud("mysql,eks").run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("Invalid DB_HOST"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"aks", "mysql,eks"})
	void readsCurrentSecretForEachPhysicalConnection(String profile) throws Exception {
		if (profile.contains("eks")) {
			pod.put("DB_HOST", "db.abcdef.ap-northeast-2.rds.amazonaws.com");
		}
		var file = directory.resolve("db.json");
		pod.put("DB_CREDENTIALS_FILE", file.toString());
		cloud(profile).run(context -> assertThat(context).hasFailed());
		Files.writeString(file, """
				{"username":"vitapet","password":"first"}
				""");
		cloud(profile).run(context -> {
			var provider = context.getBean(HikariDataSource.class).getCredentialsProvider();
			assertThat(provider.getCredentials().getPassword()).isEqualTo("first");
			Files.writeString(file, "invalid-secret");
			assertThatThrownBy(provider::getCredentials).hasMessageContaining("DB_CREDENTIALS_FILE")
					.hasMessageNotContaining("invalid-secret").hasNoCause();
			Files.writeString(file, """
					{"username":"vitapet","password":"second"}
					""");
			assertThat(provider.getCredentials().getPassword()).isEqualTo("second");
		});
	}

	@ParameterizedTest
	@ValueSource(strings = {"DB_PASSWORD", "DB_USERNAME", "DB_PORT",
			"SPRING_DATASOURCE_PASSWORD", "SPRING_DATASOURCE_HIKARI_PASSWORD"})
	void eksRejectsStaticCredentialsOrWrongPort(String key) {
		pod.put("DB_HOST", "db.abcdef.ap-northeast-2.rds.amazonaws.com");
		pod.put(key, key.equals("DB_PORT") ? "3307" : "unexpected");
		cloud("eks").run(context -> assertThat(context).hasFailed());
	}

	@ParameterizedTest
	@ValueSource(strings = {"eks", "mysql,eks"})
	void eksUsesDirectMysqlAndSharesEncryptionKeysWithAks(String profile) {
		String host = "db.abcdef.ap-northeast-2.rds.amazonaws.com";
		pod.put("DB_HOST", host);
		cloud(profile).run(aws -> {
			assertThat(aws).hasNotFailed().doesNotHaveBean(AksDatabaseConfiguration.class);
			var pool = aws.getBean(HikariDataSource.class);
			assertThat(pool.getDriverClassName()).isEqualTo("com.mysql.cj.jdbc.Driver");
			assertThat(pool.getJdbcUrl()).isEqualTo("jdbc:mysql://" + host + ":3306/vitapet");
			assertFileCredentials(pool);
			assertThat(pool.getMaximumPoolSize()).isEqualTo(5);
			assertThat(pool.getMinimumIdle()).isEqualTo(1);
			assertThat(pool.getDataSourceProperties()).containsEntry("sslMode", "VERIFY_IDENTITY");
			pod.put("DB_HOST", HOST);
			assertThat(aws.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("update");
			var source = aws.getBean(FieldCrypto.class);
			aks().run(azure -> {
				var target = azure.getBean(FieldCrypto.class);
				assertThat(target.decrypt("name", source.encrypt("name", "owner"))).isEqualTo("owner");
				assertThat(source.decrypt("name", target.encrypt("name", "dr"))).isEqualTo("dr");
				assertThat(target.phoneHash("010-123")).isEqualTo(source.phoneHash("010-123"));
			});
		});
	}

	private static void assertFileCredentials(HikariDataSource pool) {
		assertThat(pool.getPassword()).isNull();
		assertThat(pool.getCredentialsProvider()).isInstanceOf(DatabaseSecretFile.class);
		var credentials = pool.getCredentialsProvider().getCredentials();
		assertThat(credentials.getUsername()).isEqualTo("vitapet");
		assertThat(credentials.getPassword()).isEqualTo(PASSWORD);
	}

	@ParameterizedTest
	@ValueSource(strings = {"aks", "eks"})
	@ExtendWith(OutputCaptureExtension.class)
	void rejectsInvalidJsonWithoutLoggingSecret(String profile, CapturedOutput output) throws Exception {
		if (profile.equals("eks")) {
			pod.put("DB_HOST", "db.abcdef.ap-northeast-2.rds.amazonaws.com");
		}
		Files.writeString(directory.resolve("credentials.json"), "malformed-" + PASSWORD);
		cloud(profile).run(context -> {
			assertThat(context.getStartupFailure()).hasStackTraceContaining("DB_CREDENTIALS_FILE");
			assertThat(output.getAll()).doesNotContain(PASSWORD);
		});
	}
}
