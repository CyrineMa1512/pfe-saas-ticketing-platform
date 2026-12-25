package com.pfesaas.platform.identity;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class User {

    private final UUID id;
    private final String email;
    private final String displayName;
    private final PasswordHash passwordHash;
    private final UserStatus status;
    private final long authVersion;
    private final Instant createdAt;
    private final Instant updatedAt;

    public User(
            UUID id,
            String email,
            String displayName,
            PasswordHash passwordHash,
            UserStatus status,
            long authVersion,
            Instant createdAt,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.email = EmailNormalizer.normalize(email);
        this.displayName = requiredText(displayName, "displayName", 120);
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash is required");
        this.status = Objects.requireNonNull(status, "status is required");
        if (authVersion < 0) {
            throw new IllegalArgumentException("authVersion cannot be negative");
        }
        this.authVersion = authVersion;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }

    public User withPasswordHash(PasswordHash newPasswordHash, Instant changedAt) {
        return new User(
                id,
                email,
                displayName,
                Objects.requireNonNull(newPasswordHash, "newPasswordHash is required"),
                status,
                nextAuthVersion(),
                createdAt,
                requireNotBefore(changedAt, updatedAt));
    }

    public User disable(Instant disabledAt) {
        if (status == UserStatus.DISABLED) {
            return this;
        }
        return new User(
                id,
                email,
                displayName,
                passwordHash,
                UserStatus.DISABLED,
                nextAuthVersion(),
                createdAt,
                requireNotBefore(disabledAt, updatedAt));
    }

    public UUID id() {
        return id;
    }

    public String email() {
        return email;
    }

    public String displayName() {
        return displayName;
    }

    public PasswordHash passwordHash() {
        return passwordHash;
    }

    public UserStatus status() {
        return status;
    }

    public long authVersion() {
        return authVersion;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    private long nextAuthVersion() {
        return Math.incrementExact(authVersion);
    }

    private static String requiredText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String normalized = value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maxLength + " characters");
        }
        return normalized;
    }

    private static Instant requireNotBefore(Instant value, Instant lowerBound) {
        Objects.requireNonNull(value, "timestamp is required");
        if (value.isBefore(lowerBound)) {
            throw new IllegalArgumentException("timestamp cannot be before the previous update");
        }
        return value;
    }
}
