package org.springframework.samples.petclinic.config;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.serializer.support.SerializingConverter;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.SerializationException;

@Configuration(proxyBeanMethods = false)
class RedisSessionConfig {
	// Spring Session also publishes a map of session attributes on its creation channel.
	private static final ObjectInputFilter SESSION_TYPES = ObjectInputFilter.Config.createFilter(
			"maxdepth=8;maxrefs=128;maxarray=128;java.util.HashMap;java.util.Map$Entry;"
			+ "java.lang.Long;java.lang.Integer;java.lang.Number;java.lang.Enum;java.lang.String;"
			+ "org.springframework.samples.petclinic.security.CurrentUser;"
			+ "org.springframework.samples.petclinic.entity.UserRole;"
			+ "org.springframework.security.web.csrf.DefaultCsrfToken;!*");

	@Bean
	RedisSerializer<Object> springSessionDefaultRedisSerializer() {
		return new JdkSerializationRedisSerializer(new SerializingConverter(), bytes -> {
			try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
				input.setObjectInputFilter(SESSION_TYPES);
				return input.readObject();
			}
			catch (IOException | ClassNotFoundException ex) {
				throw new SerializationException("Invalid session data", ex);
			}
		});
	}
}
