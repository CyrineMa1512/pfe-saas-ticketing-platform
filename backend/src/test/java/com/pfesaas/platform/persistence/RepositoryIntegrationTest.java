package com.pfesaas.platform.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentJpaEntity;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class RepositoryIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Test
    void findsUserByNormalizedEmailAndDatabaseRejectsDuplicates() {
        String email = uniqueEmail();
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(newUser(email.toUpperCase())));

        assertTrue(userRepository.findByEmail(email).isPresent());
        assertTrue(userRepository.existsByEmail(email));
        assertFalse(userRepository.existsByEmail(uniqueEmail()));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(UserJpaEntity.fromDomain(newUser(email))));
    }

    @Test
    void findsTenantById() {
        Tenant tenant = newTenant("Support organization");
        tenantRepository.saveAndFlush(TenantJpaEntity.fromDomain(tenant));

        assertEquals(tenant.id(), tenantRepository.findById(tenant.id()).orElseThrow().toDomain().id());
        assertFalse(tenantRepository.findById(UUID.randomUUID()).isPresent());
    }

    @Test
    void scopesMembershipLookupsToTheUserAndTenantAndChecksCurrentStatusAndRole() {
        User user = newUser(uniqueEmail());
        Tenant firstTenant = newTenant("First organization");
        Tenant secondTenant = newTenant("Second organization");
        userRepository.save(UserJpaEntity.fromDomain(user));
        tenantRepository.save(TenantJpaEntity.fromDomain(firstTenant));
        tenantRepository.save(TenantJpaEntity.fromDomain(secondTenant));

        Membership adminMembership = newMembership(
                user.id(), firstTenant.id(), MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE);
        Membership inactiveMembership = newMembership(
                user.id(), secondTenant.id(), MembershipRole.USER, MembershipStatus.SUSPENDED);
        membershipRepository.save(MembershipJpaEntity.fromDomain(adminMembership));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(inactiveMembership));

        assertEquals(
                MembershipRole.TENANT_ADMIN,
                membershipRepository.findByUserIdAndTenantId(user.id(), firstTenant.id())
                        .orElseThrow()
                        .toDomain()
                        .role());
        assertTrue(membershipRepository.existsByUserIdAndTenantIdAndStatus(
                user.id(), firstTenant.id(), MembershipStatus.ACTIVE));
        assertTrue(membershipRepository.existsByUserIdAndTenantIdAndStatusAndRole(
                user.id(), firstTenant.id(), MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN));
        assertFalse(membershipRepository.existsByUserIdAndTenantIdAndStatus(
                user.id(), secondTenant.id(), MembershipStatus.ACTIVE));
        assertFalse(membershipRepository.findByUserIdAndTenantId(user.id(), UUID.randomUUID()).isPresent());
        assertEquals(2, membershipRepository.findAllByUserIdOrderByCreatedAtAsc(user.id()).size());
        assertEquals(
                1,
                membershipRepository.countByTenantIdAndStatusAndRole(
                        firstTenant.id(), MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN));
    }

    @Test
    void databaseRejectsDuplicateMembershipsForTheSameUserAndTenant() {
        User user = newUser(uniqueEmail());
        Tenant tenant = newTenant("Membership organization");
        userRepository.save(UserJpaEntity.fromDomain(user));
        tenantRepository.save(TenantJpaEntity.fromDomain(tenant));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(newMembership(
                user.id(), tenant.id(), MembershipRole.USER, MembershipStatus.ACTIVE)));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(newMembership(
                        user.id(), tenant.id(), MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE))));
    }

    @Test
    void findsPlatformRolesOnlyForTheRequestedUser() {
        User user = newUser(uniqueEmail());
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));
        UUID userId = user.id();
        platformRoleAssignmentRepository.saveAndFlush(
                PlatformRoleAssignmentJpaEntity.fromDomain(
                        new PlatformRoleAssignment(userId, PlatformRole.SUPER_ADMIN, NOW)));

        assertTrue(platformRoleAssignmentRepository.existsByUserIdAndRole(userId, PlatformRole.SUPER_ADMIN));
        assertEquals(
                1,
                platformRoleAssignmentRepository.findAllByUserIdOrderByRoleAsc(userId).size());
        assertFalse(platformRoleAssignmentRepository.existsByUserIdAndRole(
                UUID.randomUUID(), PlatformRole.SUPER_ADMIN));
    }

    @Test
    void incrementsAuthVersionAtomically() {
        User user = newUser(uniqueEmail());
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));

        assertEquals(1, userRepository.incrementAuthVersion(user.id(), NOW.plusSeconds(1)));
        assertEquals(1, userRepository.findById(user.id()).orElseThrow().toDomain().authVersion());
    }

    private static User newUser(String email) {
        return new User(
                UUID.randomUUID(),
                email,
                "Test User",
                new PasswordHash("test-hash"),
                UserStatus.ACTIVE,
                0,
                NOW,
                NOW);
    }

    private static Tenant newTenant(String name) {
        return new Tenant(UUID.randomUUID(), name, TenantStatus.ACTIVE, NOW, NOW);
    }

    private static Membership newMembership(
            UUID userId, UUID tenantId, MembershipRole role, MembershipStatus status) {
        return new Membership(
                UUID.randomUUID(), userId, tenantId, role, status, NOW, NOW);
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }
}
