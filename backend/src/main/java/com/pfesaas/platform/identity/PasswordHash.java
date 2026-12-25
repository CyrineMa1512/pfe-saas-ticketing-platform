package com.pfesaas.platform.identity;

import java.util.Objects;

public final class PasswordHash {

    private final String encodedValue;

    public PasswordHash(String encodedValue) {
        if (encodedValue == null || encodedValue.isBlank()) {
            throw new IllegalArgumentException("encodedValue is required");
        }
        this.encodedValue = encodedValue;
    }

    public String encodedValue() {
        return encodedValue;
    }

    @Override
    public String toString() {
        return "PasswordHash[REDACTED]";
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof PasswordHash passwordHash
                && encodedValue.equals(passwordHash.encodedValue);
    }

    @Override
    public int hashCode() {
        return Objects.hash(encodedValue);
    }
}
