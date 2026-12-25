package com.pfesaas.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PasswordHash;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.PlatformRoleAssignment;
import com.pfesaas.platform.identity.User;
import com.pfesaas.platform.identity.UserProfile;
import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentJpaEntity;
import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserJpaEntity;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipService;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.shared.exception.LastTenantAdminException;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantService;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class DomainServicesIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private IdentityService identityService;

    @Autowired
    private TenantService tenantService;

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @Test
    void identityServiceNormalizesEmailAndReturnsOnlySafeProfileData() {
        User user = newUser(uniqueEmail());
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(user));

        UserProfile profile = identityService.findByEmail("  " + user.email().toUpperCase() + " ")
                .orElseThrow();

        assertEquals(user.id(), profile.id());
        assertEquals(user.email(), profile.email());
        assertTrue(identityService.isActiveUser(user.id()));
        assertTrue(identityService.isEmailAvailable(uniqueEmail()));
        assertFalse(identityService.isEmailAvailable(user.email()));
        assertThrows(EntityNotFoundException.class, () -> identityService.getUser(UUID.randomUUID()));

        identityService.incrementAuthVersion(user.id(), NOW.plusSeconds(1));
        assertEquals(1, identityService.getUser(user.id()).authVersion());
        assertThrows(
                EntityNotFoundException.class,
                () -> identityService.incrementAuthVersion(UUID.randomUUID(), NOW.plusSeconds(1)));
    }

    @Test
    void platformRoleRequiresAnActiveAccount() {
        User activeUser = newUser(uniqueEmail());
        User disabledUser = newUser(uniqueEmail(), UserStatus.DISABLED);
        userRepository.save(UserJpaEntity.fromDomain(activeUser));
        userRepository.saveAndFlush(UserJpaEntity.fromDomain(disabledUser));
        platformRoleAssignmentRepository.save(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(activeUser.id(), PlatformRole.SUPER_ADMIN, NOW)));
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(disabledUser.id(), PlatformRole.SUPER_ADMIN, NOW)));

        assertTrue(identityService.hasPlatformRole(activeUser.id(), PlatformRole.SUPER_ADMIN));
        assertFalse(identityService.hasPlatformRole(disabledUser.id(), PlatformRole.SUPER_ADMIN));
        assertTrue(identityService.findPlatformRoles(disabledUser.id()).isEmpty());
    }

    @Test
    void tenantStatusCanOnlyBeChangedByAnActiveSuperAdmin() {
        User superAdmin = newUser(uniqueEmail());
        User regularUser = newUser(uniqueEmail());
        Tenant tenant = newTenant("Status organization");
        userRepository.save(UserJpaEntity.fromDomain(superAdmin));
        userRepository.save(UserJpaEntity.fromDomain(regularUser));
        tenantRepository.save(TenantJpaEntity.fromDomain(tenant));
        platformRoleAssignmentRepository.saveAndFlush(PlatformRoleAssignmentJpaEntity.fromDomain(
                new PlatformRoleAssignment(superAdmin.id(), PlatformRole.SUPER_ADMIN, NOW)));

        assertThrows(
                AccessDeniedDomainException.class,
                () -> tenantService.updateStatus(
                        regularUser.id(), tenant.id(), TenantStatus.SUSPENDED, NOW.plusSeconds(1)));
        assertEquals(
                TenantStatus.SUSPENDED,
                tenantService.updateStatus(
                                superAdmin.id(), tenant.id(), TenantStatus.SUSPENDED, NOW.plusSeconds(1))
                        .status());
        assertFalse(tenantService.isActive(tenant.id()));
    }

    @Test
    void membershipRoleAndStatusChecksUseCurrentTenantScopedDatabaseState() {
        User user = newUser(uniqueEmail());
        Tenant activeTenant = newTenant("Active organization");
        Tenant suspendedTenant = newTenant("Suspended organization", TenantStatus.SUSPENDED);
        userRepository.save(UserJpaEntity.fromDomain(user));
        tenantRepository.save(TenantJpaEntity.fromDomain(activeTenant));
        tenantRepository.save(TenantJpaEntity.fromDomain(suspendedTenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(
                newMembership(user.id(), activeTenant.id(), MembershipRole.AGENT_SUPPORT, MembershipStatus.ACTIVE)));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(
                newMembership(user.id(), suspendedTenant.id(), MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE)));

        assertTrue(membershipService.hasActiveRole(user.id(), activeTenant.id(), MembershipRole.AGENT_SUPPORT));
        assertFalse(membershipService.hasActiveRole(user.id(), activeTenant.id(), MembershipRole.TENANT_ADMIN));
        assertTrue(membershipService.findActiveMembership(user.id(), activeTenant.id()).isPresent());
        assertFalse(membershipService.findActiveMembership(user.id(), suspendedTenant.id()).isPresent());
        assertEquals(2, membershipService.findMembershipsForUser(user.id()).size());
        assertEquals(MembershipStatus.ACTIVE, membershipService
                .findMembership(user.id(), activeTenant.id()).orElseThrow().status());
    }

    @Test
    void suspendingMembershipBlocksOnlyThatTenantWithoutAffectingOtherMemberships() {
        User administrator = newUser(uniqueEmail());
        User member = newUser(uniqueEmail());
        Tenant restrictedTenant = newTenant("Restricted organization");
        Tenant otherTenant = newTenant("Unchanged organization");
        userRepository.save(UserJpaEntity.fromDomain(administrator));
        userRepository.save(UserJpaEntity.fromDomain(member));
        tenantRepository.save(TenantJpaEntity.fromDomain(restrictedTenant));
        tenantRepository.save(TenantJpaEntity.fromDomain(otherTenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(
                newMembership(
                        administrator.id(),
                        restrictedTenant.id(),
                        MembershipRole.TENANT_ADMIN,
                        MembershipStatus.ACTIVE)));
        membershipRepository.save(MembershipJpaEntity.fromDomain(
                newMembership(member.id(), restrictedTenant.id(), MembershipRole.USER, MembershipStatus.ACTIVE)));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(
                newMembership(member.id(), otherTenant.id(), MembershipRole.USER, MembershipStatus.ACTIVE)));

        membershipService.updateStatus(
                administrator.id(),
                member.id(),
                restrictedTenant.id(),
                MembershipStatus.SUSPENDED,
                NOW.plusSeconds(1));

        assertTrue(membershipService.findActiveMembership(member.id(), restrictedTenant.id()).isEmpty());
        assertTrue(membershipService.findActiveMembership(member.id(), otherTenant.id()).isPresent());
    }

    @Test
    void tenantAdminCanUpdateOnlyMembershipsWithinTheirTenant() {
        User admin = newUser(uniqueEmail());
        User target = newUser(uniqueEmail());
        Tenant adminTenant = newTenant("Admin organization");
        Tenant otherTenant = newTenant("Other organization");
        userRepository.save(UserJpaEntity.fromDomain(admin));
        userRepository.save(UserJpaEntity.fromDomain(target));
        tenantRepository.save(TenantJpaEntity.fromDomain(adminTenant));
        tenantRepository.save(TenantJpaEntity.fromDomain(otherTenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(
                newMembership(admin.id(), adminTenant.id(), MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE)));
        membershipRepository.save(MembershipJpaEntity.fromDomain(
                newMembership(target.id(), adminTenant.id(), MembershipRole.USER, MembershipStatus.ACTIVE)));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(
                newMembership(target.id(), otherTenant.id(), MembershipRole.USER, MembershipStatus.ACTIVE)));

        Membership changed = membershipService.updateStatus(
                admin.id(), target.id(), adminTenant.id(), MembershipStatus.SUSPENDED, NOW.plusSeconds(1));

        assertEquals(MembershipStatus.SUSPENDED, changed.status());
        assertEquals(
                MembershipStatus.ACTIVE,
                membershipRepository.findByUserIdAndTenantId(target.id(), otherTenant.id())
                        .orElseThrow()
                        .toDomain()
                        .status());
        assertThrows(
                AccessDeniedDomainException.class,
                () -> membershipService.updateStatus(
                        admin.id(), target.id(), otherTenant.id(), MembershipStatus.SUSPENDED, NOW.plusSeconds(1)));
    }

    @Test
    void lastActiveTenantAdminCannotBeSuspendedOrLeave() {
        User admin = newUser(uniqueEmail());
        Tenant firstTenant = newTenant("First admin organization");
        Tenant secondTenant = newTenant("Second admin organization");
        userRepository.save(UserJpaEntity.fromDomain(admin));
        tenantRepository.save(TenantJpaEntity.fromDomain(firstTenant));
        tenantRepository.save(TenantJpaEntity.fromDomain(secondTenant));
        membershipRepository.save(MembershipJpaEntity.fromDomain(
                newMembership(admin.id(), firstTenant.id(), MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE)));
        membershipRepository.saveAndFlush(MembershipJpaEntity.fromDomain(
                newMembership(admin.id(), secondTenant.id(), MembershipRole.TENANT_ADMIN, MembershipStatus.ACTIVE)));

        assertThrows(
                LastTenantAdminException.class,
                () -> membershipService.updateStatus(
                        admin.id(), admin.id(), firstTenant.id(), MembershipStatus.SUSPENDED, NOW.plusSeconds(1)));
        assertThrows(
                LastTenantAdminException.class,
                () -> membershipService.updateStatus(
                        admin.id(), admin.id(), secondTenant.id(), MembershipStatus.LEFT, NOW.plusSeconds(1)));
        assertEquals(
                1,
                membershipRepository.countByTenantIdAndStatusAndRole(
                        firstTenant.id(), MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN));
        assertEquals(
                1,
                membershipRepository.countByTenantIdAndStatusAndRole(
                        secondTenant.id(), MembershipStatus.ACTIVE, MembershipRole.TENANT_ADMIN));
    }

    private static User newUser(String email) {
        return newUser(email, UserStatus.ACTIVE);
    }

    private static User newUser(String email, UserStatus status) {
        return new User(
                UUID.randomUUID(),
                email,
                "Test User",
                new PasswordHash("test-hash"),
                status,
                0,
                NOW,
                NOW);
    }

    private static Tenant newTenant(String name) {
        return newTenant(name, TenantStatus.ACTIVE);
    }

    private static Tenant newTenant(String name, TenantStatus status) {
        return new Tenant(UUID.randomUUID(), name, status, NOW, NOW);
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
