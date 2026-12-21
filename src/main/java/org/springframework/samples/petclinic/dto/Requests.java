package org.springframework.samples.petclinic.dto;

import java.time.*;
import java.util.Set;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.samples.petclinic.entity.UserStatus;

public final class Requests {
	private Requests() {}

	public record Credentials(@NotBlank @Size(max = 100) String loginId,
			@NotBlank @Size(min = 8, max = 128) String password) {}

	public record Signup(@Valid @NotNull Credentials credentials, @NotBlank @Size(max = 100) String name,
			@NotBlank @Pattern(regexp = "[0-9+() -]{1,30}") @Pattern(regexp = ".*[0-9].*") String phone) {}

	public record Profile(@NotBlank @Size(max = 150) String name, @NotBlank @Size(max = 255) String address,
			@NotBlank @Size(max = 30) String phone) {}

	public record Application(@Valid @NotNull Profile hospital, @NotBlank @Size(max = 30) String applicantPhone) {}

	public record Name(@NotBlank @Size(max = 100) String name) {}

	public record Status(@NotNull UserStatus status) {}

	public record Staff(@NotBlank @Size(max = 100) String name, @NotNull Set<@NotNull @Positive Long> specialtyIds) {}

	public record NewVet(@Valid @NotNull Credentials credentials, @Valid @NotNull Staff staff) {}

	public record PetInput(@NotBlank @Size(max = 100) String name, @NotNull @Positive Long typeId,
			@NotNull @PastOrPresent LocalDate birthDate) {}

	public record Booking(@NotNull @Positive Long hospitalId, @NotNull @Positive Long vetId,
			@NotNull @Positive Long petId, @NotNull @Future LocalDateTime scheduledAt) {}

	public record Schedule(@NotNull @Future LocalDateTime scheduledAt) {}

	public record Treatment(@NotBlank @Size(max = 100000) String diagnosis, @Size(max = 100000) String prescription) {}

	public record CustomerProfile(@NotBlank @Size(max = 100) String name,
			@NotBlank @Pattern(regexp = "[0-9+() -]{1,30}") @Pattern(regexp = ".*[0-9].*") String phone) {}

	public record Availability(@NotNull @Positive Long hospitalId, @NotNull @Positive Long vetId,
			@NotNull @Positive Long petId, @NotNull @FutureOrPresent LocalDate date) {}
}
