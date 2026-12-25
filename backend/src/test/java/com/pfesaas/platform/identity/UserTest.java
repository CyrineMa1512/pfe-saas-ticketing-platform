package com.pfesaas.platform.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void normalizesEmailAndKeepsPasswordHashOutOfItsStringRepresentation() {
        User user = new User(
                UUID.randomUUID(),
                "  Support@Example.com ",
                "Support User",
                new PasswordHash("encoded-secret"),
                UserStatus.ACTIVE,
                0,
                CREATED_AT,
                CREATED_AT);

        assertEquals("support@example.com", user.email());
        assertTrue(user.passwordHash().toString().contains("REDACTED"));
        assertFalse(user.passwordHash().toString().contains("encoded-secret"));
    }

    @Test
    void disablingUserAdvancesAuthVersionAndDoesNotMutateTheOriginal() {
        User user = new User(
                UUID.randomUUID(),
                "support@example.com",
                "Support User",
                new PasswordHash("encoded-secret"),
                UserStatus.ACTIVE,
                2,
                CREATED_AT,
                CREATED_AT);

        User disabled = user.disable(CREATED_AT.plusSeconds(1));

        assertEquals(UserStatus.ACTIVE, user.status());
        assertEquals(2, user.authVersion());
        assertEquals(UserStatus.DISABLED, disabled.status());
        assertEquals(3, disabled.authVersion());
        assertNotSame(user, disabled);
    }

    @Test
    void rejectsEmailWithoutExactlyOneAtSign() {
        assertThrows(IllegalArgumentException.class, () -> new User(
                UUID.randomUUID(),
                "invalid-email",
                "Support User",
                new PasswordHash("encoded-secret"),
                UserStatus.ACTIVE,
                0,
                CREATED_AT,
                CREATED_AT));
    }

    @Test
    void rejectsAChangeTimestampEarlierThanTheLastUpdate() {
        User user = new User(
                UUID.randomUUID(),
                "support@example.com",
                "Support User",
                new PasswordHash("encoded-secret"),
                UserStatus.ACTIVE,
                0,
                CREATED_AT,
                CREATED_AT);

        assertThrows(
                IllegalArgumentException.class,
                () -> user.disable(CREATED_AT.minusSeconds(1)));
    }
}
