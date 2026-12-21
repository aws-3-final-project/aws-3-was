CREATE TABLE hospital_applications (
    id              BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    hospital_name   VARCHAR(150) NOT NULL,
    address         VARCHAR(255) NOT NULL,
    phone           VARCHAR(30) NOT NULL,
    applicant_phone_encrypted VARBINARY(256) NOT NULL,
    status          ENUM('PENDING', 'APPROVED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
    submitted_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE hospitals (
    id             BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT NOT NULL UNIQUE,
    name           VARCHAR(150) NOT NULL,
    address        VARCHAR(255) NOT NULL,
    phone          VARCHAR(30) NOT NULL,
    CONSTRAINT fk_hospitals_application
        FOREIGN KEY (application_id) REFERENCES hospital_applications (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE users (
    id            BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    login_id      VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role          ENUM('ADMIN', 'CUSTOMER', 'HOSPITAL_MANAGER', 'VET') NOT NULL,
    hospital_id   BIGINT NULL,
    status        ENUM('ACTIVE', 'SUSPENDED', 'WITHDRAWN') NOT NULL DEFAULT 'ACTIVE',
    session_version BIGINT NOT NULL DEFAULT 0,
    created_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    last_login_at DATETIME(6) NULL,
    deleted_at    DATETIME(6) NULL,
    CONSTRAINT chk_users_withdrawal CHECK (
        (status = 'WITHDRAWN') = (deleted_at IS NOT NULL)
    ),
    CONSTRAINT fk_users_hospital
        FOREIGN KEY (hospital_id) REFERENCES hospitals (id),
    CONSTRAINT chk_users_hospital_role CHECK (
        (role IN ('ADMIN', 'CUSTOMER') AND hospital_id IS NULL)
        OR
        (role IN ('HOSPITAL_MANAGER', 'VET') AND hospital_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE owners (
    id      BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    name_encrypted  VARBINARY(512) NOT NULL,
    phone_encrypted VARBINARY(256) NOT NULL,
    phone_hash      BINARY(32) NOT NULL COMMENT 'HMAC-SHA-256 of normalized phone, separate key',
    INDEX ix_owners_phone_hash (phone_hash),
    CONSTRAINT fk_owners_user
        FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE vets (
    id          BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    hospital_id BIGINT NOT NULL,
    user_id     BIGINT NOT NULL UNIQUE,
    name        VARCHAR(100) NOT NULL,
    CONSTRAINT fk_vets_hospital
        FOREIGN KEY (hospital_id) REFERENCES hospitals (id),
    CONSTRAINT fk_vets_user
        FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE specialties (
    id   BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE vet_specialties (
    vet_id       BIGINT NOT NULL,
    specialty_id BIGINT NOT NULL,
    PRIMARY KEY (vet_id, specialty_id),
    CONSTRAINT fk_vet_specialties_vet
        FOREIGN KEY (vet_id) REFERENCES vets (id),
    CONSTRAINT fk_vet_specialties_specialty
        FOREIGN KEY (specialty_id) REFERENCES specialties (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE types (
    id   BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE pets (
    id         BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id   BIGINT NOT NULL,
    type_id    BIGINT NOT NULL,
    name       VARCHAR(100) NOT NULL,
    birth_date DATE NOT NULL,
    CONSTRAINT fk_pets_owner
        FOREIGN KEY (owner_id) REFERENCES owners (id),
    CONSTRAINT fk_pets_type
        FOREIGN KEY (type_id) REFERENCES types (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE appointments (
    id           BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    hospital_id  BIGINT NOT NULL,
    vet_id       BIGINT NOT NULL,
    pet_id       BIGINT NOT NULL,
    scheduled_at DATETIME(6) NOT NULL,
    status       ENUM('REQUESTED', 'APPROVED', 'COMPLETED', 'CANCELLED')
                 NOT NULL DEFAULT 'REQUESTED',
    CONSTRAINT fk_appointments_hospital
        FOREIGN KEY (hospital_id) REFERENCES hospitals (id),
    CONSTRAINT fk_appointments_vet
        FOREIGN KEY (vet_id) REFERENCES vets (id),
    CONSTRAINT fk_appointments_pet
        FOREIGN KEY (pet_id) REFERENCES pets (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE medical_records (
    id             BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    appointment_id BIGINT NOT NULL UNIQUE,
    vet_id         BIGINT NOT NULL,
    diagnosis_encrypted    MEDIUMBLOB NOT NULL,
    prescription_encrypted MEDIUMBLOB NULL,
    recorded_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_medical_records_appointment
        FOREIGN KEY (appointment_id) REFERENCES appointments (id),
    CONSTRAINT fk_medical_records_vet
        FOREIGN KEY (vet_id) REFERENCES vets (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
