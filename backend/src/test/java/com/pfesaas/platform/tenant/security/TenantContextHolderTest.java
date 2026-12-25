package com.pfesaas.platform.tenant.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.tenant.TenantStatus;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantContextHolderTest {

    @AfterEach
    void clearContext() {
        TenantContextHolder.clear();
    }

    @Test
    void contextIsIsolatedBetweenConcurrentThreads() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch contextsSet = new CountDownLatch(2);
        CountDownLatch inspectContexts = new CountDownLatch(1);
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        try {
            Future<UUID> first = executor.submit(() -> verifyThreadContext(tenantA, contextsSet, inspectContexts));
            Future<UUID> second = executor.submit(() -> verifyThreadContext(tenantB, contextsSet, inspectContexts));

            contextsSet.await();
            assertNull(TenantContextHolder.getContext());
            inspectContexts.countDown();
            assertEquals(tenantA, first.get());
            assertEquals(tenantB, second.get());
        } finally {
            inspectContexts.countDown();
            executor.shutdownNow();
        }
    }

    private UUID verifyThreadContext(UUID tenantId, CountDownLatch contextsSet, CountDownLatch inspectContexts)
            throws InterruptedException {
        try {
            TenantContextHolder.setContext(new TenantContext(
                    tenantId, UUID.randomUUID(), MembershipRole.USER, TenantStatus.ACTIVE));
            contextsSet.countDown();
            inspectContexts.await();
            return TenantContextHolder.requireContext().tenantId();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
