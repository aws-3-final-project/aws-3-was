package org.springframework.samples.petclinic.config;

import java.time.LocalTime;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("vitapet.appointment")
public record AppointmentHours(LocalTime openTime, LocalTime closeTime) {
	public static final int SLOT_MINUTES = 30;

	public AppointmentHours {
		if (!openTime.isBefore(closeTime) || !aligned(openTime) || !aligned(closeTime)) {
			throw new IllegalArgumentException("운영 시간은 정각 또는 30분 단위이며 시작 시각이 종료 시각보다 빨라야 합니다");
		}
	}

	public static boolean aligned(LocalTime time) {
		return time.getMinute() % SLOT_MINUTES == 0 && time.getSecond() == 0 && time.getNano() == 0;
	}

	public boolean contains(LocalTime time) {
		return !time.isBefore(openTime) && time.isBefore(closeTime);
	}
}
