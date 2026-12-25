package com.pfesaas.platform.identity.auth.security;

import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionRevocationService {

    private final UserRepository userRepository;
    private final ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepositoryProvider;

    public SessionRevocationService(
            UserRepository userRepository,
            ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepositoryProvider) {
        this.userRepository = userRepository;
        this.sessionRepositoryProvider = sessionRepositoryProvider;
    }

    @Transactional
    public void revokeAllSessionsForUser(UUID userId) {
        Objects.requireNonNull(userId, "userId is required");
        String email = userRepository.findEmailById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User"));

        FindByIndexNameSessionRepository<? extends Session> sessionRepository =
                sessionRepositoryProvider.getIfAvailable();
        if (sessionRepository == null) {
            // Non-web application contexts have no HTTP sessions to revoke.
            return;
        }
        sessionRepository.findByPrincipalName(email).keySet().forEach(sessionRepository::deleteById);
    }
}
