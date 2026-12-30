package org.springframework.samples.petclinic;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class CloudLoggingTest {
	static class LoggingOnly {}

	@ParameterizedTest
	@CsvSource({"'mysql,eks',default", "'mysql,eks',false", "aks,default", "'mysql,eks',true", "aks,true"})
	void stdoutIsAlwaysJsonAndFilesAreOptIn(String profiles, String enabled, @TempDir Path dir,
			CapturedOutput output) throws Exception {
		var path = dir.resolve("logs");
		var previous = System.setProperty("LOG_DIR", path.toString());
		try {
			var app = new SpringApplicationBuilder(LoggingOnly.class)
					.web(WebApplicationType.NONE).profiles(profiles.split(","));
			String[] args = enabled.equals("default") ? new String[0] : new String[]{"--logs.enabled=" + enabled};
			try (var context = app.run(args)) {
				LoggerFactory.getLogger(CloudLoggingTest.class).info("cloud-logging-probe");
				assertProbe(output.getOut());
				if (enabled.equals("true")) {
					assertProbe(Files.readString(path.resolve("app.log")));
				}
				else {
					assertThat(path).doesNotExist();
				}
			}
		}
		finally {
			if (previous == null) {
				System.clearProperty("LOG_DIR");
			}
			else {
				System.setProperty("LOG_DIR", previous);
			}
		}
	}

	private static void assertProbe(String logs) {
		var probe = logs.lines().filter(line -> line.contains("cloud-logging-probe")).toList();
		assertThat(probe).hasSize(1);
		var event = JsonMapper.builder().build().readTree(probe.getFirst());
		assertThat(event.path("message").stringValue()).isEqualTo("cloud-logging-probe");
		assertThat(event.path("level").stringValue()).isEqualTo("INFO");
		assertThat(event.has("timestamp") && event.has("service") && event.has("env")).isTrue();
	}
}
