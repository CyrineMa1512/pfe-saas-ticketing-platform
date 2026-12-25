package com.pfesaas.platform.identity;

import com.pfesaas.platform.identity.auth.security.SessionRevocationService;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {

    private final UserRepository userRepository;
    private final PlatformRoleAssignmentRepository platformRoleAssignmentRepository;
    private final SessionRevocationService sessionRevocationService;

    public IdentityService(
            UserRepository userRepository,
            PlatformRoleAssignmentRepository platformRoleAssignmentRepository,
            SessionRevocationService sessionRevocationService) {
        this.userRepository = userRepository;
        this.platformRoleAssignmentRepository = platformRoleAssignmentRepository;
        this.sessionRevocationService = sessionRevocationService;
    }

    @Transactional(readOnly = true)
    public Optional<UserProfile> findByEmail(String email) {
        return userRepository.findByEmail(EmailNormalizer.normalize(email))
                .map(entity -> UserProfile.from(entity.toDomain()));
    }

    @Transactional(readOnly = true)
    public UserProfile getUser(UUID userId) {
        Objects.requireNonNull(userId, "userId is required");
        return userRepository.findById(userId)
                .map(entity -> UserProfile.from(entity.toDomain()))
                .orElseThrow(() -> new EntityNotFoundException("User"));
    }

    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        return !userRepository.existsByEmail(EmailNormalizer.normalize(email));
    }

    @Transactional(readOnly = true)
    public boolean isActiveUser(UUID userId) {
        Objects.requireNonNull(userId, "userId is required");
        return userRepository.existsByIdAndStatus(userId, UserStatus.ACTIVE);
    }

    @Transactional(readOnly = true)
    public List<PlatformRole> findPlatformRoles(UUID userId) {
        Objects.requireNonNull(userId, "userId is required");
        if (!isActiveUser(userId)) {
            return List.of();
        }
        return platformRoleAssignmentRepository.findAllByUserIdOrderByRoleAsc(userId).stream()
                .map(entity -> entity.toDomain().role())
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean hasPlatformRole(UUID userId, PlatformRole role) {
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(role, "role is required");
        return isActiveUser(userId)
                && platformRoleAssignmentRepository.existsByUserIdAndRole(userId, role);
    }

    @Transactional
    public void incrementAuthVersion(UUID userId, Instant changedAt) {
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(changedAt, "changedAt is required");
        if (userRepository.incrementAuthVersion(userId, changedAt) == 0) {
            throw new EntityNotFoundException("User");
        }
        sessionRevocationService.revokeAllSessionsForUser(userId);
    }

    @Transactional
    public void disableUser(UUID userId, Instant disabledAt) {
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(disabledAt, "disabledAt is required");
        if (userRepository.disableById(userId, UserStatus.DISABLED, disabledAt) == 0
                && !userRepository.existsById(userId)) {
            throw new EntityNotFoundException("User");
        }
        sessionRevocationService.revokeAllSessionsForUser(userId);
    }
}
