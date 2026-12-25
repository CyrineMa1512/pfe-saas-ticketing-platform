package com.pfesaas.platform.identity;

import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "uk_users_email";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserProfile register(String email, String displayName, String password) {
        String normalizedEmail = EmailNormalizer.normalize(email);
        validatePasswordLength(password);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateEmailException();
        }

        Instant now = Instant.now();
        User user = new User(
                UUID.randomUUID(),
                normalizedEmail,
                displayName,
                new PasswordHash(passwordEncoder.encode(password)),
                UserStatus.ACTIVE,
                0,
                now,
                now);
        try {
            userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        } catch (DataIntegrityViolationException exception) {
            if (isEmailUniqueConstraintViolation(exception)) {
                throw new DuplicateEmailException(exception);
            }
            throw exception;
        }
        return UserProfile.from(user);
    }

    private static void validatePasswordLength(String password) {
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("password is required");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("password exceeds BCrypt's 72-byte limit");
        }
    }

    private static boolean isEmailUniqueConstraintViolation(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && EMAIL_UNIQUE_CONSTRAINT.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
