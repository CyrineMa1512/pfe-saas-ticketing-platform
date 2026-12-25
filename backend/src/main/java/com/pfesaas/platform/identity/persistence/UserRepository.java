package com.pfesaas.platform.identity.persistence;

import com.pfesaas.platform.identity.UserStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserJpaEntity, UUID> {

    long count();

    Optional<UserJpaEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByIdAndStatus(UUID id, UserStatus status);

    @Query("SELECT user.email FROM UserJpaEntity user WHERE user.id = :userId")
    Optional<String> findEmailById(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserJpaEntity user
            SET user.status = :disabledStatus,
                user.authVersion = user.authVersion + 1,
                user.updatedAt = :updatedAt
            WHERE user.id = :userId AND user.status <> :disabledStatus
            """)
    int disableById(
            @Param("userId") UUID userId,
            @Param("disabledStatus") UserStatus disabledStatus,
            @Param("updatedAt") Instant updatedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE UserJpaEntity user
            SET user.authVersion = user.authVersion + 1,
                user.updatedAt = :updatedAt
            WHERE user.id = :userId
            """)
    int incrementAuthVersion(@Param("userId") UUID userId, @Param("updatedAt") Instant updatedAt);
}
