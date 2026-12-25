package com.pfesaas.platform.membership;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MembershipTest {

    @Test
    void oneUserCanHaveDifferentRolesInDifferentTenants() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Membership firstTenant = new Membership(
                UUID.randomUUID(),
                userId,
                UUID.randomUUID(),
                MembershipRole.TENANT_ADMIN,
                MembershipStatus.ACTIVE,
                now,
                now);
        Membership secondTenant = new Membership(
                UUID.randomUUID(),
                userId,
                UUID.randomUUID(),
                MembershipRole.USER,
                MembershipStatus.ACTIVE,
                now,
                now);

        assertEquals(firstTenant.userId(), secondTenant.userId());
        assertNotEquals(firstTenant.tenantId(), secondTenant.tenantId());
        assertNotEquals(firstTenant.role(), secondTenant.role());
    }
}
