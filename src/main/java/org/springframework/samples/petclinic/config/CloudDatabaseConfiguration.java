package org.springframework.samples.petclinic.config;

import java.util.Set;
import java.util.regex.Pattern;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@Profile({"aks", "eks"})
class CloudDatabaseConfiguration {
	private static final Pattern SERVICE_DNS = Pattern.compile(
			"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*");

	// Check the effective configuration, including overrides from the shared Helm chart, before connecting.
	@Bean
	HikariDataSource dataSource(DataSourceProperties properties, ConfigurableEnvironment env) {
		boolean aks = env.matchesProfiles("aks");
		if (aks) {
			AksEnvironmentValidator.validate(env);
			Assert.state("validate".equals(env.getProperty("spring.jpa.hibernate.ddl-auto"))
					&& "never".equals(env.getProperty("spring.sql.init.mode")), "AKS requires validate and SQL init disabled");
		}

		String host = env.getProperty("DB_HOST", "");
		String port = env.getProperty("DB_PORT", "3306");
		boolean directHost = aks ? host.endsWith(".mysql.database.azure.com")
				: host.matches("[a-z0-9-]+[.][a-z0-9]+[.]ap-northeast-2[.]rds[.]amazonaws[.]com");
		Assert.state(host.length() <= 253 && SERVICE_DNS.matcher(host).matches() && directHost, "Invalid DB_HOST");
		Assert.state("3306".equals(port), "Invalid DB_PORT");
		String url = "jdbc:mysql://" + host + ":" + port + "/vitapet";
		String driver = "com.mysql.cj.jdbc.Driver";
		Assert.state(url.equals(properties.getUrl()) && driver.equals(properties.getDriverClassName())
				&& properties.getJndiName() == null, "Cloud profile requires the direct DB URL and MySQL driver");

		String file = env.getProperty("DB_CREDENTIALS_FILE");
		Assert.state(StringUtils.hasText(file), "Missing DB_CREDENTIALS_FILE");
		Assert.state(!env.containsProperty("DB_USERNAME") && !env.containsProperty("DB_PASSWORD"),
				"Use only DB_CREDENTIALS_FILE for cloud DB credentials");
		Assert.state(!StringUtils.hasLength(properties.getUsername()) && !StringUtils.hasLength(properties.getPassword()),
				"Remove cloud datasource credential overrides");

		var pool = new HikariDataSource();
		pool.setDriverClassName(driver);
		pool.setJdbcUrl(url);
		Binder.get(env).bind("spring.datasource.hikari", Bindable.ofInstance(pool));
		Assert.state(url.equals(pool.getJdbcUrl()) && driver.equals(pool.getDriverClassName())
				&& pool.getUsername() == null && pool.getPassword() == null && pool.getCredentialsProvider() == null,
				"Conflicting cloud Hikari connection settings");
		Assert.state(pool.getMaximumPoolSize() > 0 && pool.getMinimumIdle() <= pool.getMaximumPoolSize(),
				"Invalid cloud Hikari pool size");
		var options = pool.getDataSourceProperties();
		Assert.state(pool.getDataSourceClassName() == null && pool.getDataSourceJNDI() == null
				&& pool.getConnectionInitSql() == null
				&& Set.of("sslMode", "connectTimeout", "socketTimeout").containsAll(options.stringPropertyNames()),
				"Unexpected cloud JDBC configuration");
		Assert.state("VERIFY_IDENTITY".equals(options.getProperty("sslMode")), "Cloud profile requires TLS VERIFY_IDENTITY");
		var provider = new DatabaseSecretFile(file);
		provider.getCredentials(); // Validate the mount before starting the pool.
		pool.setCredentialsProvider(provider);
		return pool;
	}
}
