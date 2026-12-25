package com.pfesaas.platform.identity.persistence;

import com.pfesaas.platform.identity.PlatformRole;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class PlatformRoleAssignmentId implements Serializable {

    private UUID userId;
    private PlatformRole role;

    public PlatformRoleAssignmentId() {
    }

    public PlatformRoleAssignmentId(UUID userId, PlatformRole role) {
        this.userId = userId;
        this.role = role;
    }

    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof PlatformRoleAssignmentId assignmentId
                && Objects.equals(userId, assignmentId.userId)
                && role == assignmentId.role;
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, role);
    }
}
