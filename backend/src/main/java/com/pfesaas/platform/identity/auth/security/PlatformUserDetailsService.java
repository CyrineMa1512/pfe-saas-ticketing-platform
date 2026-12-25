package com.pfesaas.platform.identity.auth.security;

import com.pfesaas.platform.identity.EmailNormalizer;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.persistence.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

public class PlatformUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public PlatformUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalizedEmail;
        try {
            normalizedEmail = EmailNormalizer.normalize(username);
        } catch (IllegalArgumentException exception) {
            throw new UsernameNotFoundException("Invalid credentials");
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .map(entity -> entity.toDomain())
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));

        // Check account status after password verification so failures stay uniform.
        return new AuthenticatedUserPrincipal(
                user.id(), user.email(), user.passwordHash().encodedValue(), user.authVersion());
    }
}
