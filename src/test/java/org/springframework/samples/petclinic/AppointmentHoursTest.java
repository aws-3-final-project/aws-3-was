package org.springframework.samples.petclinic;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.samples.petclinic.config.AppointmentHours;
import org.springframework.samples.petclinic.exception.ApiValidationException;
import org.springframework.samples.petclinic.repository.AppointmentRepository;
import org.springframework.samples.petclinic.service.AppointmentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AppointmentHoursTest {
	@Test
	void customHoursExcludePastCurrentAndOccupiedSlots() {
		var hours = new AppointmentHours(LocalTime.of(10, 0), LocalTime.of(12, 0));
		var clock = Clock.fixed(Instant.parse("2030-05-10T01:30:00Z"), ZoneId.of("Asia/Seoul"));
		var date = LocalDate.of(2030, 5, 10);
		var repository = mock(AppointmentRepository.class);
		when(repository.occupiedTimes(1L, 2L, date.atTime(10, 0), date.atTime(12, 0)))
				.thenReturn(List.of(date.atTime(11, 0)));
		var service = new AppointmentService(repository, hours, clock);

		assertThat(service.availableSlots(1L, 2L, date)).containsExactly(date.atTime(11, 30));
		assertThatThrownBy(() -> service.checkSlot(1L, 2L, date.atTime(12, 0), null))
				.isInstanceOf(ApiValidationException.class);
	}

	@Test
	void rejectsPastDatesAtSeoulMidnightAndNonFutureStarts() {
		var hours = new AppointmentHours(LocalTime.of(9, 0), LocalTime.of(18, 0));
		var repository = mock(AppointmentRepository.class);
		var seoul = ZoneId.of("Asia/Seoul");
		var midnight = Clock.fixed(Instant.parse("2030-05-09T15:00:00Z"), seoul);
		var date = LocalDate.of(2030, 5, 10);
		var service = new AppointmentService(repository, hours, midnight);
		assertThatThrownBy(() -> service.availableSlots(1L, 2L, date.minusDays(1)))
				.isInstanceOf(ApiValidationException.class).hasMessageContaining("FutureOrPresent");
		assertThat(service.availableSlots(1L, 2L, date)).hasSize(18);

		var now = Clock.fixed(Instant.parse("2030-05-10T01:30:00Z"), seoul);
		var daytime = new AppointmentService(repository, hours, now);
		for (var start : List.of(date.atTime(10, 0), date.atTime(10, 30))) {
			assertThatThrownBy(() -> daytime.checkSlot(1L, 2L, start, null))
					.isInstanceOf(ApiValidationException.class).hasMessageContaining("Future");
		}
		daytime.checkSlot(1L, 2L, date.atTime(11, 0), null);
	}

	@Test
	void rejectsEmptyReversedOrMisalignedHours() {
		var nine = LocalTime.of(9, 0);
		assertThatIllegalArgumentException().isThrownBy(() -> new AppointmentHours(nine, nine));
		assertThatIllegalArgumentException().isThrownBy(() -> new AppointmentHours(nine, nine.minusHours(1)));
		assertThatIllegalArgumentException().isThrownBy(() -> new AppointmentHours(nine, nine.plusMinutes(45)));
	}
}
